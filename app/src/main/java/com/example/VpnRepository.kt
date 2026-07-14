package com.example

import kotlinx.coroutines.flow.Flow

class VpnRepository(private val vpnHistoryDao: VpnHistoryDao) {

    val allHistory: Flow<List<VpnHistory>> = vpnHistoryDao.getAllHistory()

    suspend fun fetchServers(): List<VpnServer> {
        return VpnGateApi.fetchServers()
    }

    suspend fun insertHistory(history: VpnHistory) {
        vpnHistoryDao.insertHistory(history)
    }

    suspend fun clearHistory() {
        vpnHistoryDao.clearAllHistory()
    }
}
