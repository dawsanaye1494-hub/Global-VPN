package com.example

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader

object VpnGateApi {
    private val client = OkHttpClient.Builder().build()
    private const val API_URL = "https://www.vpngate.net/api/iphone/"

    suspend fun fetchServers(): List<VpnServer> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(API_URL)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw Exception("Unexpected HTTP response code $response")
                val body = response.body ?: throw Exception("Response body is empty")
                
                val servers = mutableListOf<VpnServer>()
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String?
                    var headerFound = false
                    while (reader.readLine().also { line = it } != null) {
                        val currentLine = line ?: continue
                        if (currentLine.startsWith("#HostName")) {
                            headerFound = true
                            continue
                        }
                        if (currentLine.startsWith("*") || !headerFound) {
                            continue
                        }
                        
                        val parts = currentLine.split(",")
                        if (parts.size >= 11) {
                            try {
                                val openVpnConfig = if (parts.size > 14) parts[14] else parts[parts.size - 1]
                                val server = VpnServer(
                                    hostName = parts[0],
                                    ip = parts[1],
                                    score = parts[2].toLongOrNull() ?: 0L,
                                    ping = parts[3].toIntOrNull() ?: 0,
                                    speed = parts[4].toLongOrNull() ?: 0L,
                                    countryLong = parts[5],
                                    countryShort = parts[6],
                                    numVpnConnections = parts[7].toLongOrNull() ?: 0L,
                                    operatorName = parts[8],
                                    message = parts[9],
                                    openVpnConfigDataBase64 = openVpnConfig
                                )
                                servers.add(server)
                            } catch (e: Exception) {
                                Log.e("VpnGateApi", "Error parsing line: $currentLine", e)
                            }
                        }
                    }
                }
                servers
            }
        } catch (e: Exception) {
            Log.e("VpnGateApi", "Failed to fetch VPN servers from $API_URL", e)
            emptyList()
        }
    }
}
