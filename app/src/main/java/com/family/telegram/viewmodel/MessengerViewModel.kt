package com.family.telegram.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.family.telegram.data.local.*
import com.family.telegram.data.remote.*
import com.google.gson.Gson
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

class MessengerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("tg_prefs", Context.MODE_PRIVATE)
    private val db = AppDatabase.get(app)
    private val api = ApiClient()
    private val socket = RealtimeSocket(api.client)
    private val gson = Gson()

    val isDarkTheme = MutableStateFlow(true)
    val isLoggedIn = MutableStateFlow(prefs.getString("token", null) != null)
    val myDisplayName = MutableStateFlow(prefs.getString("display_name", "") ?: "")
    val authError = MutableStateFlow<String?>(null)
    val isAuthLoading = MutableStateFlow(false)

    val chats: StateFlow<List<ChatEntity>> = db.chatDao().observeChats()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val familyUsers = MutableStateFlow<List<UserDto>>(emptyList())
    val typingStatusByChat = MutableStateFlow>(emptyMap())

    private var activeChatId: Int? = null

    init {
        observeSocketEvents()
        if (isLoggedIn.value) {
            startSession()
        }
    }

    private fun token(): String = prefs.getString("token", "") ?: ""
    private fun myUserId(): Int = prefs.getInt("user_id", -1)

    fun toggleTheme() {
        isDarkTheme.value = !isDarkTheme.value
    }

    fun register(invite: String, username: String, name: String, pass: String) {
        viewModelScope.launch {
            isAuthLoading.value = true
            authError.value = null
            try {
                val res = api.register(invite, username, name, pass)
                saveSession(res)
            } catch (e: Exception) {
                authError.value = e.message
            } finally {
                isAuthLoading.value = false
            }
        }
    }

    fun login(username: String, pass: String) {
        viewModelScope.launch {
            isAuthLoading.value = true
            authError.value = null
            try {
                val res = api.login(username, pass)
                saveSession(res)
            } catch (e: Exception) {
                authError.value = e.message
            } finally {
                isAuthLoading.value = false
            }
        }
    }

    private fun saveSession(res: AuthResponse) {
        prefs.edit()
            .putString("token", res.token)
            .putInt("user_id", res.user.id)
            .putString("display_name", res.user.display_name)
            .apply()
        myDisplayName.value = res.user.display_name
        isLoggedIn.value = true
        startSession()
    }

    private fun startSession() {
        val t = token()
        if (t.isEmpty()) return
        socket.connect(t)
        refreshChats()
        refreshUsers()
    }

    fun refreshChats() {
        viewModelScope.launch {
            runCatching {
                val remote = api.fetchChats(token())
                db.chatDao().upsertChats(remote.map {
                    ChatEntity(
                        id = it.id, title = it.title, isGroup = it.is_group,
                        avatarColor = it.avatar_color, isOnline = it.is_online,
                        lastMessage = it.last_message, lastTimestamp = it.last_timestamp,
                        lastSenderIsMe = it.last_sender_is_me,
                        lastMessageStatus = it.last_message_status,
                        unreadCount = it.unread_count
                    )
                })
            }
        }
    }

    fun refreshUsers() {
        viewModelScope.launch {
            runCatching { familyUsers.value = api.fetchUsers(token()) }
        }
    }

    fun openDirectChat(userId: Int, onReady: (Int) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val chatId = api.createDirectChat(token(), userId)
                refreshChats()
                onReady(chatId)
            }
        }
    }

    fun enterChat(chatId: Int) {
        activeChatId = chatId
        viewModelScope.launch {
            db.chatDao().clearUnread(chatId)
            socket.sendJson(mapOf("type" to "mark_read", "chat_id" to chatId))
            runCatching {
                val remoteMsgs = api.fetchMessages(token(), chatId)
                db.messageDao().upsertMessages(remoteMsgs.map {
                    MessageEntity(
                        clientId = it.client_id, serverId = it.server_id, chatId = it.chat_id,
                        senderId = it.sender_id, senderName = it.sender_name, text = it.text,
                        timestamp = it.timestamp, isMine = it.is_mine, status = it.status
                    )
                })
            }
        }
    }

    fun leaveChat() {
        activeChatId = null
    }

    fun observeMessages(chatId: Int): Flow<List<MessageEntity>> =
        db.messageDao().observeMessages(chatId)

    fun sendMessage(chatId: Int, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val clientId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        viewModelScope.launch {
            // درج آنی در دیتابیس محلی با وضعیت ساعت (0) برای سرعت لحظه‌ای تلگرام
            db.messageDao().upsertMessage(
                MessageEntity(
                    clientId = clientId, serverId = null, chatId = chatId,
                    senderId = myUserId(), senderName = myDisplayName.value,
                    text = clean, timestamp = now, isMine = true, status = 0
                )
            )
            db.chatDao().updateLastMessage(chatId, clean, now, isMine = true, status = 0)
            socket.sendJson(mapOf(
                "type" to "send_message", "chat_id" to chatId,
                "client_id" to clientId, "text" to clean
            ))
        }
    }

    fun sendTyping(chatId: Int, isTyping: Boolean) {
        socket.sendJson(mapOf("type" to "typing", "chat_id" to chatId, "is_typing" to isTyping))
    }

    private fun observeSocketEvents() {
        viewModelScope.launch {
            socket.events.collect { json ->
                when (json.get("type")?.asString) {
                    "message_ack" -> {
                        val clientId = json.get("client_id").asString
                        val serverId = json.get("server_id").asInt
                        val chatId = json.get("chat_id").asInt
                        val ts = json.get("timestamp").asLong
                        db.messageDao().markSent(clientId, serverId, ts)
                        val chat = chats.value.find { it.id == chatId }
                        if (chat != null && chat.lastSenderIsMe) {
                            db.chatDao().updateLastMessage(chatId, chat.lastMessage, ts, true, 1)
                        }
                    }

                    "new_message" -> {
                        val dto = gson.fromJson(json.getAsJsonObject("message"), MessageDto::class.java)
                        db.messageDao().upsertMessage(
                            MessageEntity(
                                clientId = dto.client_id, serverId = dto.server_id,
                                chatId = dto.chat_id, senderId = dto.sender_id,
                                senderName = dto.sender_name, text = dto.text,
                                timestamp = dto.timestamp, isMine = false, status = dto.status
                            )
                        )
                        db.chatDao().updateLastMessage(dto.chat_id, dto.text, dto.timestamp, false, 1)
                        if (activeChatId == dto.chat_id) {
                            socket.sendJson(mapOf("type" to "mark_read", "chat_id" to dto.chat_id))
                        } else {
                            db.chatDao().incrementUnread(dto.chat_id)
                        }
                        refreshChats()
                    }

                    "messages_read" -> {
                        val chatId = json.get("chat_id").asInt
                        db.messageDao().markAllMineRead(chatId)
                        db.chatDao().markLastMessageRead(chatId)
                    }

                    "typing" -> {
                        val chatId = json.get("chat_id").asInt
                        val name = json.get("user_name").asString
                        val isTyping = json.get("is_typing").asBoolean
                        val current = typingStatusByChat.value.toMutableMap()
                        current[chatId] = if (isTyping) "$name در حال نوشتن..." else null
                        typingStatusByChat.value = current
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        socket.disconnect()
    }
}
