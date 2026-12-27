package com.example.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object FormatUtils {
    private val isoFormats = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    )

    fun parseIsoToMillis(raw: String?): Long {
        if (raw.isNullOrBlank()) return System.currentTimeMillis()
        for (pattern in isoFormats) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = parser.parse(raw.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next format
            }
        }
        return System.currentTimeMillis()
    }

    fun formatRelativeTime(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diff = (nowMillis - timestampMillis).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        val weeks = days / 7L
        val months = days / 30L
        val years = days / 365L
        return when {
            minutes < 2 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days < 7 -> "${days}d ago"
            weeks < 5 -> "${weeks}w ago"
            months < 12 -> "${months}mo ago"
            else -> "${years}y ago"
        }
    }

    fun formatViewCount(views: Long): String {
        if (views <= 0L) return ""
        return when {
            views >= 1_000_000_000L -> String.format(Locale.US, "%.1fB views", views / 1_000_000_000.0)
            views >= 1_000_000L -> String.format(Locale.US, "%.1fM views", views / 1_000_000.0)
            views >= 1_000L -> String.format(Locale.US, "%.0fK views", views / 1_000.0)
            else -> "$views views"
        }
    }

    fun formatCompactCount(count: Int): String {
        return when {
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
            else -> count.toString()
        }
    }

    fun formatSeconds(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun extractYouTubeVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val directIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")
        if (directIdRegex.matches(trimmed)) return trimmed

        val patterns = listOf(
            Regex("(?:youtube\\.com/watch\\?(?:.*&)?v=)([a-zA-Z0-9_-]{11})"),
            Regex("(?:youtu\\.be/)([a-zA-Z0-9_-]{11})"),
            Regex("(?:youtube\\.com/shorts/)([a-zA-Z0-9_-]{11})"),
            Regex("(?:youtube\\.com/embed/)([a-zA-Z0-9_-]{11})"),
            Regex("(?:youtube\\.com/live/)([a-zA-Z0-9_-]{11})"),
            Regex("(?:youtube-nocookie\\.com/embed/)([a-zA-Z0-9_-]{11})"),
        )
        for (regex in patterns) {
            val match = regex.find(trimmed)
            if (match != null && match.groupValues.size > 1) {
                return match.groupValues[1]
            }
        }
        return null
    }

    fun extractInitials(title: String): String {
        val words = title.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            words.isEmpty() -> "PP"
            words.size == 1 -> words[0].take(2).uppercase(Locale.US)
            else -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
        }
    }

    fun accentFromName(name: String): Long {
        val palette = listOf(
            0xFFFF4557L,
            0xFF38BDF8L,
            0xFF34D399L,
            0xFFF59E0BL,
            0xFF6366F1L,
            0xFFEC4899L,
            0xFF14B8A6L,
            0xFFFB923CL,
        )
        val idx = abs(name.hashCode()) % palette.size
        return palette[idx]
    }
}
