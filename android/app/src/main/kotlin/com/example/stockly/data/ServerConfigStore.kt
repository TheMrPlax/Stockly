package com.example.stockly.data

import android.content.Context

class ServerConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("stockly_prefs", Context.MODE_PRIVATE)

    fun load(): ServerConfig {
        val host = prefs.getString(KEY_HOST, ServerConfig.DEFAULT_HOST) ?: ServerConfig.DEFAULT_HOST
        val port = prefs.getInt(KEY_PORT, ServerConfig.DEFAULT_PORT)
        return ServerConfig(host = host, port = port)
    }

    fun save(config: ServerConfig) {
        prefs.edit()
            .putString(KEY_HOST, config.host.trim())
            .putInt(KEY_PORT, config.port)
            .apply()
    }

    companion object {
        private const val KEY_HOST = "server_host"
        private const val KEY_PORT = "server_port"
    }
}
