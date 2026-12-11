package com.ken1dot.spartanlauncher

/**
 * The app list as of the last full PackageManager scan, saved so a cold start can show
 * Start straight away (icons come from the existing icon cache) and rescan quietly after.
 */
internal data class AppSnapshotEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val installedAt: Long,
    val updatedAt: Long,
    val isSystemApp: Boolean,
    val canUninstall: Boolean,
    val isDefaultDialer: Boolean
)

private val SnapshotBreaks = Regex("[\t\r\n]")

internal fun encodeAppSnapshot(entries: List<AppSnapshotEntry>): String =
    entries.joinToString("\n") { e ->
        val flags = (if (e.isSystemApp) 1 else 0) or (if (e.canUninstall) 2 else 0) or (if (e.isDefaultDialer) 4 else 0)
        listOf(e.packageName, e.activityName, e.label.replace(SnapshotBreaks, " "),
            e.installedAt, e.updatedAt, flags).joinToString("\t")
    }

/** Malformed lines are skipped; an unreadable file just means a normal full scan. */
internal fun decodeAppSnapshot(text: String): List<AppSnapshotEntry> =
    text.lineSequence().mapNotNull { line ->
        val f = line.split('\t')
        if (f.size != 6 || f[0].isEmpty() || f[1].isEmpty()) return@mapNotNull null
        val flags = f[5].toIntOrNull() ?: return@mapNotNull null
        AppSnapshotEntry(f[0], f[1], f[2], f[3].toLongOrNull() ?: 0L, f[4].toLongOrNull() ?: 0L,
            flags and 1 != 0, flags and 2 != 0, flags and 4 != 0)
    }.toList()
