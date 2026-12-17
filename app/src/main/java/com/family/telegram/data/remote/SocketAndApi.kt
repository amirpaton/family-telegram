package com.family.telegram.data.remote

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

const val BASE_HOST = "video-replacement-big-superb.trycloudflare.com" // برای گوشی واقعی IP سیستم یا سرور را وارد کنید
const val HTTP_BASE = "http://$BASE_HOST"
const val WS_BASE = "ws://$BASE_HOST/ws"

data class AuthResponse(val token: String, val user: UserDto)
data class UserDto(val id: Int, val username: String, val display_name: String, val avatar_color: Int = 0, val online: Boolean = false)

data class ChatDto(
    val id: Int, val title: String, val is_group: Boolean, val avatar_color: Int,
    val is_online: Boolean, val last_message: String, val last_timestamp: Long,
    val last_sender_is_me: Boolean, val last_message_status: Int, val unread_count: Int
)

data class MessageDto(
    val server_id: Int, val client_id: String, val chat_id: Int, val sender_id: Int,
    val sender_name: String, val text: String, val timestamp: Long, val is_mine: Boolean, val status: Int
)

class ApiClient {
    private val gson = Gson()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS) // حفظ اتصال پایدار سوکت
        .build()

    suspend fun register(invite: String, username: String, name: String, pass: String): AuthResponse =
        withContext(Dispatchers.IO) {
            val body = gson.toJson(mapOf(
                "invite_code" to invite, "username" to username,
                "display_name" to name, "password" to pass
            )).toRequestBody(jsonType)
            val req = Request.Builder().url("$HTTP_BASE/auth/register").post(body).build()
            client.newCall(req).execute().use { res ->
                val text = res.body?.string() ?: ""
                if (!res.isSuccessful) throw Exception(extractError(text))
                gson.fromJson(text, AuthResponse::class.java)
            }
        }

    suspend fun login(username: String, pass: String): AuthResponse = withContext(Dispatchers.IO) {
        val body = gson.toJson(mapOf("username" to username, "password" to pass)).toRequestBody(jsonType)
        val req = Request.Builder().url("$HTTP_BASE/auth/login").post(body).build()
        client.newCall(req).execute().use { res ->
            val text = res.body?.string() ?: ""
            if (!res.isSuccessful) throw Exception(extractError(text))
            gson.fromJson(text, AuthResponse::class.java)
        }
    }

    suspend fun fetchChats(token: String): List<ChatDto> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$HTTP_BASE/chats")
            .header("Authorization", "Bearer $token").build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val type = object : TypeToken<List<ChatDto>>() {}.type
            gson.fromJson(res.body?.string() ?: "[]", type)
        }
    }

    suspend fun fetchMessages(token: String, chatId: Int): List<MessageDto> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$HTTP_BASE/chats/$chatId/messages")
            .header("Authorization", "Bearer $token").build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val type = object : TypeToken<List<MessageDto>>() {}.type
            gson.fromJson(res.body?.string() ?: "[]", type)
        }
    }

    suspend fun fetchUsers(token: String): List<UserDto> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$HTTP_BASE/users")
            .header("Authorization", "Bearer $token").build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val type = object : TypeToken<List<UserDto>>() {}.type
            gson.fromJson(res.body?.string() ?: "[]", type)
        }
    }

    suspend fun createDirectChat(token: String, targetUserId: Int): Int = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$HTTP_BASE/chats/direct/$targetUserId")
            .header("Authorization", "Bearer $token")
            .post("".toRequestBody(jsonType)).build()
        client.newCall(req).execute().use { res ->
            val obj = gson.fromJson(res.body?.string() ?: "{}", JsonObject::class.java)
            obj.get("chat_id").asInt
        }
    }

    private fun extractError(raw: String): String = try {
        gson.fromJson(raw, JsonObject::class.java).get("detail").asString
    } catch (_: Exception) { "خطا در ارتباط با سرور" }
}

class RealtimeSocket(private val client: OkHttpClient) {
    private val gson = Gson()
    private var webSocket: WebSocket? = null
    private var activeToken: String? = null
    private var shouldReconnect = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _events = MutableSharedFlow<JsonObject>(extraBufferCapacity = 64)
    val events = _events.asSharedFlow()

    fun connect(token: String) {
        activeToken = token
        shouldReconnect = true
        openSocket(token)
    }

    private fun openSocket(token: String) {
        webSocket?.cancel()
        val req = Request.Builder().url("$WS_BASE?token=$token").build()
        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val json = gson.fromJson(text, JsonObject::class.java)
                    _events.tryEmit(json)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect) return
        scope.launch {
            delay(3000)
            activeToken?.let { openSocket(it) }
        }
    }

    fun sendJson(payload: Map<String, Any>) {
        webSocket?.send(gson.toJson(payload))
    }

    fun disconnect() {
        shouldReconnect = false
        webSocket?.close(1000, "logout")
    }
}



