package com.example

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vpn_history")
data class VpnHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val serverName: String,
    val country: String,
    val countryCode: String,
    val flag: String,
    val ip: String,
    val bytesSent: Long,
    val bytesReceived: Long,
    val durationSeconds: Int,
    val timestamp: Long = System.currentTimeMillis()
)
