package com.miu.phone

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MiuWearableService : WearableListenerService() {

    private val netExecutor = Executors.newSingleThreadExecutor()
    private lateinit var prefs: SharedPreferences

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("MiuPhonePrefs", Context.MODE_PRIVATE)
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == "/miu_cmd") {
            val params = String(messageEvent.data)
            val intent = android.content.Intent("com.miu.MIU_BT_RX")
            intent.setPackage(packageName)
            intent.putExtra("CMD", params)
            sendBroadcast(intent)
            val ip = prefs.getString("RobotIP", "")
            
            if (!ip.isNullOrEmpty()) {
                val robotBaseUrl = if (ip.startsWith("http")) ip else "http://$ip"
                val urlString = "$robotBaseUrl/cmd?$params"
                
                netExecutor.submit {
                    try {
                        val conn = URL(urlString).openConnection() as HttpURLConnection
                        conn.connectTimeout = 1000
                        conn.readTimeout = 1000
                        conn.requestMethod = "GET"
                        conn.responseCode
                        conn.disconnect()
                        Log.d("MiuWearableService", "Sent to Robot: $urlString")
                    } catch (e: Exception) {
                        Log.e("MiuWearableService", "Failed to send to robot: ${e.message}")
                    }
                }
            } else {
                Log.e("MiuWearableService", "No Robot IP saved!")
            }
        } else {
            super.onMessageReceived(messageEvent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        netExecutor.shutdown()
    }
}
