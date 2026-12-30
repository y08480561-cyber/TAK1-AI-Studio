package com.vibe.app.presentation.common

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun parseColorHex(hex: String, fallback: Color = Color(0xFF4F46E5)): Color {
    return runCatching { Color(AndroidColor.parseColor(hex)) }.getOrDefault(fallback)
}

fun formatRelativeTime(timestampMs: Long?): String {
    if (timestampMs == null || timestampMs <= 0L) return "Never"
    val diff = System.currentTimeMillis() - timestampMs
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
    }
}

fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.getDefault(), "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}

fun shareExportedFile(context: Context, path: String?, title: String = "Share project bundle") {
    if (path.isNullOrBlank()) {
        Toast.makeText(context, "Run a successful build first to generate an export package.", Toast.LENGTH_SHORT).show()
        return
    }
    val file = File(path)
    if (!file.exists()) {
        Toast.makeText(context, "Build archive not found. Please rebuild.", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }.onFailure {
        Toast.makeText(context, "Unable to share file: ${it.message}", Toast.LENGTH_SHORT).show()
    }
}
