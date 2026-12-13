package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" or "model"
    val content: String,
    val executedAction: String? = null,
    val imageUri: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_notes")
data class MemoryNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "MEMORY", // MEMORY, NOTE, REMINDER
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_macros")
data class CustomMacroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val triggerPhrase: String,
    val actionType: String, // SPEAK_AND_AI, OPEN_APP, TORCH_ON, TORCH_OFF, WEB_SEARCH
    val actionPayload: String,
    val spokenConfirmation: String,
    val enabled: Boolean = true
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 16): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET content = :content, executedAction = :action WHERE id = :id")
    suspend fun updateMessage(id: Long, content: String, action: String?)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_notes ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<MemoryNoteEntity>>

    @Query("SELECT * FROM memory_notes ORDER BY timestamp DESC LIMIT 25")
    suspend fun getSnapshot(): List<MemoryNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: MemoryNoteEntity): Long

    @Query("DELETE FROM memory_notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MacroDao {
    @Query("SELECT * FROM custom_macros ORDER BY id DESC")
    fun observeAll(): Flow<List<CustomMacroEntity>>

    @Query("SELECT * FROM custom_macros WHERE enabled = 1")
    suspend fun getEnabledMacros(): List<CustomMacroEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(macro: CustomMacroEntity): Long

    @Query("DELETE FROM custom_macros WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [ChatMessageEntity::class, MemoryNoteEntity::class, CustomMacroEntity::class],
    version = 1,
    exportSchema = false
)
abstract class UltronDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun memoryDao(): MemoryDao
    abstract fun macroDao(): MacroDao

    companion object {
        @Volatile
        private var INSTANCE: UltronDatabase? = null

        fun getInstance(context: Context): UltronDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UltronDatabase::class.java,
                    "ultron_neural_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
