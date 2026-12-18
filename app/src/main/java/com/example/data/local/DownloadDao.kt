package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTask
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadTask>>

    @Query("SELECT * FROM download_tasks WHERE id = :id")
    suspend fun getById(id: Long): DownloadTask?

    @Query("SELECT * FROM download_tasks WHERE status IN (:statuses)")
    suspend fun getByStatuses(statuses: List<DownloadStatus>): List<DownloadTask>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: DownloadTask): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<DownloadTask>): List<Long>

    @Update
    suspend fun update(task: DownloadTask)

    @Query(
        "UPDATE download_tasks SET status = :status, progress = :progress, " +
            "downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, " +
            "outputPathOrUri = :outputPath, errorMessage = :error WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        status: DownloadStatus,
        progress: Float,
        downloadedBytes: Long,
        totalBytes: Long,
        outputPath: String? = null,
        error: String? = null
    )

    @Delete
    suspend fun delete(task: DownloadTask)

    @Query("DELETE FROM download_tasks WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()
}
