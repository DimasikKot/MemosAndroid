package me.mudkip.moememos.data.model

data class SyncStatus(
    val syncing: Boolean = false,
    val unsyncedCount: Int = 0,
    val errorMessage: String? = null,
    val upload: UploadProgress? = null
)

data class UploadProgress(
    val filename: String,
    val fraction: Float
)
