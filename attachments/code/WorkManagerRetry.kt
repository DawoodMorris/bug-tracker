class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result =
        when (ServiceLocator.repository(applicationContext).sync()) {
            is SyncResult.Success   -> Result.success()
            is SyncResult.Retryable -> if (runAttemptCount < 8) Result.retry() else Result.failure()
            is SyncResult.Permanent -> Result.failure()
        }
}

object SyncScheduler {
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("issue-sync", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}