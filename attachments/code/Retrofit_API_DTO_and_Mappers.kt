data class IssueDto(
    val id: Long?,
    val clientId: String,
    val title: String,
    val description: String,
    val priority: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false
)

interface IssueApi {
    @GET("issues") suspend fun getIssues(@Query("since") since: Long): List<IssueDto>
    @POST("issues") suspend fun create(@Body issue: IssueDto): IssueDto
    @PUT("issues/{id}") suspend fun update(@Path("id") id: Long, @Body issue: IssueDto): IssueDto
    @DELETE("issues/{id}") suspend fun delete(@Path("id") id: Long)
}

fun IssueEntity.toDto() = IssueDto(
    id = remoteId, clientId = id, title = title, description = description,
    priority = priority.name, status = status.name, createdAt = createdAt, updatedAt = updatedAt
)

fun IssueDto.toEntity() = IssueEntity(
    id = clientId, remoteId = id, title = title, description = description,
    priority = Priority.valueOf(priority), status = Status.valueOf(status),
    createdAt = createdAt, updatedAt = updatedAt, syncState = SyncState.SYNCED
)