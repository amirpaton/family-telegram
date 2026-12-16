package com.family.telegram.data.local

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val isGroup: Boolean,
    val avatarColor: Int,
    val isOnline: Boolean,
    val lastMessage: String,
    val lastTimestamp: Long,
    val lastSenderIsMe: Boolean,
    val lastMessageStatus: Int, // 0: Pending, 1: Sent, 2: Read
    val unreadCount: Int
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val clientId: String,
    val serverId: Int?,
    val chatId: Int,
    val senderId: Int,
    val senderName: String,
    val text: String,
    val timestamp: Long,
    val isMine: Boolean,
    val status: Int // 0: ساعت (در حال ارسال), 1: یک تیک, 2: دو تیک
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY lastTimestamp DESC")
    fun observeChats(): Flow<List<ChatEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChats(chats: List<ChatEntity>)

    @Query("UPDATE chats SET lastMessage = :text, lastTimestamp = :ts, lastSenderIsMe = :isMine, lastMessageStatus = :status WHERE id = :chatId")
    suspend fun updateLastMessage(chatId: Int, text: String, ts: Long, isMine: Boolean, status: Int)

    @Query("UPDATE chats SET unreadCount = 0 WHERE id = :chatId")
    suspend fun clearUnread(chatId: Int)

    @Query("UPDATE chats SET unreadCount = unreadCount + 1 WHERE id = :chatId")
    suspend fun incrementUnread(chatId: Int)

    @Query("UPDATE chats SET lastMessageStatus = 2 WHERE id = :chatId AND lastSenderIsMe = 1")
    suspend fun markLastMessageRead(chatId: Int)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY timestamp DESC")
    fun observeMessages(chatId: Int): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<MessageEntity>)

    @Query("UPDATE messages SET serverId = :serverId, status = 1, timestamp = :ts WHERE clientId = :clientId")
    suspend fun markSent(clientId: String, serverId: Int, ts: Long)

    @Query("UPDATE messages SET status = 2 WHERE chatId = :chatId AND isMine = 1 AND status < 2")
    suspend fun markAllMineRead(chatId: Int)
}

@Database(entities = [ChatEntity::class, MessageEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "family_telegram.db"
            ).build().also { INSTANCE = it }
        }
    }
}
