package com.example.stockly.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun relativeTime(millis: Long?, now: Long = System.currentTimeMillis()): String {
    if (millis == null) return "never"
    val s = ((now - millis) / 1000).coerceAtLeast(0)
    return when {
        s < 5 -> "just now"
        s < 60 -> "${s}s ago"
        s < 3600 -> "${s / 60}m ago"
        s < 86_400 -> "${s / 3600}h ago"
        else -> "${s / 86_400}d ago"
    }
}

fun clockTime(millis: Long): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))

fun formatUptime(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m ${seconds % 60}s"
}
