package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// Entities
@Entity(tableName = "chat_sessions")
data class ChatSession(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val mode: String, // "GENERAL_QA", "REPO_ANALYSIS", "REFACTORING"
    val repoOwner: String? = null,
    val repoName: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sessionId: Int,
    val role: String, // "user", "model"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val searchQueries: String? = null, // Raw semicolon-separated string
    val citations: String? = null // Format: Title1|||Uri1;;;Title2|||Uri2
)

@Entity(
    tableName = "synced_repositories",
    indices = [Index(value = ["owner", "name"], unique = true)]
)
data class SyncedRepository(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val owner: String,
    val name: String,
    val defaultBranch: String,
    val description: String?,
    val syncedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "synced_files",
    foreignKeys = [
        ForeignKey(
            entity = SyncedRepository::class,
            parentColumns = ["id"],
            childColumns = ["repoId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("repoId"), Index(value = ["repoId", "path"], unique = true)]
)
data class SyncedFile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val repoId: Int,
    val path: String,
    val size: Int,
    val content: String? = null,
    val documentation: String? = null,
    val refactoringSuggestion: String? = null
)

// DAOs
@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY timestamp DESC")
    fun getAllSessions(): Flow<List<ChatSession>>

    @Query("SELECT * FROM chat_sessions WHERE id = :id")
    suspend fun getSessionById(id: Int): ChatSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSession): Long

    @Delete
    suspend fun deleteSession(session: ChatSession)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getMessagesForSession(sessionId: Int): Flow<List<ChatMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage): Long
}

@Dao
interface RepositoryDao {
    @Query("SELECT * FROM synced_repositories ORDER BY syncedAt DESC")
    fun getAllRepositories(): Flow<List<SyncedRepository>>

    @Query("SELECT * FROM synced_repositories WHERE owner = :owner AND name = :name LIMIT 1")
    suspend fun getRepository(owner: String, name: String): SyncedRepository?

    @Query("SELECT * FROM synced_repositories WHERE id = :id")
    suspend fun getRepositoryById(id: Int): SyncedRepository?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepository(repo: SyncedRepository): Long

    @Delete
    suspend fun deleteRepository(repo: SyncedRepository)

    @Query("SELECT * FROM synced_files WHERE repoId = :repoId ORDER BY path ASC")
    fun getFilesForRepository(repoId: Int): Flow<List<SyncedFile>>

    @Query("SELECT * FROM synced_files WHERE repoId = :repoId AND path = :path LIMIT 1")
    suspend fun getFileByPath(repoId: Int, path: String): SyncedFile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFile(file: SyncedFile): Long

    @Update
    suspend fun updateFile(file: SyncedFile)

    @Query("UPDATE synced_files SET content = :content WHERE id = :fileId")
    suspend fun updateFileContent(fileId: Int, content: String)

    @Query("UPDATE synced_files SET documentation = :docs WHERE id = :fileId")
    suspend fun updateFileDocs(fileId: Int, docs: String?)

    @Query("UPDATE synced_files SET refactoringSuggestion = :refact WHERE id = :fileId")
    suspend fun updateFileRefactoring(fileId: Int, refact: String?)
}

// Database
@Database(
    entities = [ChatSession::class, ChatMessage::class, SyncedRepository::class, SyncedFile::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun repositoryDao(): RepositoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "repo_ai_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
