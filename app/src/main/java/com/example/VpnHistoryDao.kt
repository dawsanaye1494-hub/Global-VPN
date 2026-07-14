package com.example

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VpnHistoryDao {
    @Query("SELECT * FROM vpn_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<VpnHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: VpnHistory)

    @Query("DELETE FROM vpn_history")
    suspend fun clearAllHistory()
}
