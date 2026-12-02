enum class Priority { LOW, MEDIUM, HIGH, CRITICAL }
enum class Status { OPEN, IN_PROGRESS, RESOLVED, CLOSED }
enum class SyncState { SYNCED, PENDING_CREATE, PENDING_UPDATE, PENDING_DELETE, FAILED, DRAFT }

@Entity(tableName = "issues")
data class IssueEntity(
    @PrimaryKey @ColumnInfo(name = "issueId") val id: String = UUID.randomUUID().toString(),
    val remoteId: Long? = null,
    val title: String,
    val description: String,
    val priority: Priority = Priority.MEDIUM,
    val status: Status = Status.OPEN,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val syncState: SyncState = SyncState.PENDING_CREATE,
    val lastError: String? = null
)

@Dao
interface IssueDao {
    @Query("SELECT * FROM issues WHERE syncState NOT IN ('PENDING_DELETE', 'DRAFT') ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE issueId = :id")
    suspend fun getById(id: String): IssueEntity?

    @Query("SELECT * FROM issues WHERE syncState IN ('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')")
    suspend fun getPending(): List<IssueEntity>

    @Upsert
    suspend fun upsert(issue: IssueEntity)

    @Query("DELETE FROM issues WHERE issueId = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [IssueEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun issueDao(): IssueDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "bugtracker.db"
            ).build().also { INSTANCE = it }
        }
    }
}