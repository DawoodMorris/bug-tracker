sealed class SyncResult<out T> {
    data class Success<T>(val data: T) : SyncResult<T>()
    data class Retryable(val cause: Throwable) : SyncResult<Nothing>()
    data class Permanent(val code: Int, val message: String) : SyncResult<Nothing>()
}

inline fun <T, R> SyncResult<T>.map(transform: (T) -> R): SyncResult<R> = when (this) {
    is SyncResult.Success -> SyncResult.Success(transform(data))
    is SyncResult.Retryable -> this
    is SyncResult.Permanent -> this
}

suspend fun <T> safeApiCall(block: suspend () -> T): SyncResult<T> = try {
    SyncResult.Success(block())
} catch (e: IOException) {
    SyncResult.Retryable(e)
} catch (e: HttpException) {
    val code = e.code()
    if (code >= 500 || code == 408 || code == 429) SyncResult.Retryable(e)
    else SyncResult.Permanent(code, e.message())
}