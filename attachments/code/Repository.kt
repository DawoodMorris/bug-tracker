private const val DRAFT_ID = "draft"

class SyncPrefs(context: Context) {
    private val sp = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    var lastSync: Long
        get() = sp.getLong("last", 0L)
        set(v) = sp.edit().putLong("last", v).apply()
}

class IssueRepository(
    private val dao: IssueDao,
    private val api: IssueApi,
    private val prefs: SyncPrefs
) {
    val issues: Flow<List<IssueEntity>> = dao.observeAll()

    // ---- Local-first CRUD ----
    suspend fun create(title: String, description: String, priority: Priority) =
        dao.upsert(IssueEntity(title = title, description = description, priority = priority))

    suspend fun update(issue: IssueEntity) {
        val next = if (issue.syncState == SyncState.PENDING_CREATE) SyncState.PENDING_CREATE
                   else SyncState.PENDING_UPDATE
        dao.upsert(issue.copy(updatedAt = System.currentTimeMillis(), syncState = next))
    }

    suspend fun delete(issue: IssueEntity) {
        if (issue.remoteId == null) dao.deleteById(issue.id)          // never reached the server
        else dao.upsert(issue.copy(syncState = SyncState.PENDING_DELETE)) // tombstone
    }

    // ---- Draft handling ----
    suspend fun saveDraft(title: String, description: String) {
        if (title.isBlank() && description.isBlank()) return
        dao.upsert(IssueEntity(id = DRAFT_ID, title = title, description = description,
                               syncState = SyncState.DRAFT))
    }
    suspend fun loadDraft() = dao.getById(DRAFT_ID)
    suspend fun clearDraft() = dao.deleteById(DRAFT_ID)

    // ---- Bidirectional sync ----
    suspend fun sync(): SyncResult<Unit> {
        for (issue in dao.getPending()) {
            when (val r = push(issue)) {
                is SyncResult.Retryable -> return r   // stop; rows stay pending
                is SyncResult.Permanent -> dao.upsert(
                    issue.copy(syncState = SyncState.FAILED, lastError = "HTTP ${r.code}: ${r.message}")
                )
                is SyncResult.Success -> Unit
            }
        }
        return pull()
    }

    private suspend fun push(i: IssueEntity): SyncResult<Unit> = when (i.syncState) {
        SyncState.PENDING_CREATE -> safeApiCall { api.create(i.toDto()) }.map { dto ->
            dao.upsert(i.copy(remoteId = dto.id, syncState = SyncState.SYNCED, lastError = null))
        }
        SyncState.PENDING_UPDATE -> safeApiCall { api.update(i.remoteId!!, i.toDto()) }.map {
            dao.upsert(i.copy(syncState = SyncState.SYNCED, lastError = null))
        }
        SyncState.PENDING_DELETE -> safeApiCall { api.delete(i.remoteId!!) }.map {
            dao.deleteById(i.id)
        }
        else -> SyncResult.Success(Unit)
    }

    private suspend fun pull(): SyncResult<Unit> =
        safeApiCall { api.getIssues(prefs.lastSync) }.map { remote ->
            for (dto in remote) {
                val local = dao.getById(dto.clientId)
                when {
                    dto.deleted -> dao.deleteById(dto.clientId)
                    local == null ||
                        local.syncState == SyncState.SYNCED ||
                        dto.updatedAt > local.updatedAt -> dao.upsert(dto.toEntity()) // last-write-wins
                }
            }
            prefs.lastSync = remote.maxOfOrNull { it.updatedAt } ?: prefs.lastSync
        }
}