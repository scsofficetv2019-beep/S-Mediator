package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.PlaybackPosition
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackPositionDao {
    @Query("SELECT * FROM playback_positions")
    fun observeAll(): Flow<List<PlaybackPosition>>

    @Query("SELECT * FROM playback_positions WHERE uriKey = :uriKey LIMIT 1")
    suspend fun getByUri(uriKey: String): PlaybackPosition?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PlaybackPosition)

    @Query("DELETE FROM playback_positions WHERE uriKey = :uriKey")
    suspend fun deleteByUri(uriKey: String)
}
