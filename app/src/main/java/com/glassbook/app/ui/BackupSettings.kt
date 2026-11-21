package com.glassbook.app.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.BackupStatus
import com.glassbook.app.data.BackupSummary
import kotlinx.coroutines.launch

/** A backup waiting for a yes. */
private data class PendingRestore(val json: String, val summary: BackupSummary)

/**
 * Settings > Backup (1.0, from GlassCast 2.1): the library as a file you
 * keep, for moving phones. What's in it is in data/Backup.kt. Restoring asks
 * first, with where and when the backup was made.
 */
@Composable
internal fun BackupGroup() {
    val context = LocalContext.current
    val app = context.applicationContext as GlassBookApp
    val status by app.backup.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingRestore?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) app.backup.saveTo(uri)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val json = app.backup.readFile(uri)
            val summary = json?.let(app.backup::summarize)
            if (json == null || summary == null) {
                app.backup.setStatus(BackupStatus.Failed(tr("That file isn't a GlassBook backup")))
            } else {
                pending = PendingRestore(json, summary)
            }
        }
    }

    SettingsGroup(tr("BACKUP")) {
        GroupRow(
            icon = Icons.Outlined.SaveAlt,
            color = Badge.Green,
            label = tr("Save a backup file"),
            onClick = { runCatching { save.launch(app.backup.fileName()) } },
            trailing = { Chevron() }
        )
        GroupDivider()
        GroupRow(
            icon = Icons.Outlined.Restore,
            color = Badge.Orange,
            label = tr("Restore a backup file"),
            onClick = {
                runCatching { open.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }
            },
            trailing = { Chevron() }
        )
        StatusLines(status)
    }

    pending?.let { p ->
        ConfirmSheet(
            artUrl = "",
            title = tr("Restore this backup?"),
            subtitle = listOf(p.summary.device, formatBackupTime(context, p.summary.createdAt))
                .filter { it.isNotBlank() }.joinToString(" · "),
            meta = tr("{0} BOOKS · {1} BOOKMARKS", p.summary.books, p.summary.bookmarks),
            action = tr("Restore"),
            icon = Icons.Outlined.Restore,
            destructive = false,
            onConfirm = { app.backup.restore(p.json) },
            onDismiss = { pending = null }
        )
    }
}

/** Under the rows: what a backup or restore is doing, and how it ended. */
@Composable
private fun StatusLines(status: BackupStatus) {
    val app = LocalContext.current.applicationContext as GlassBookApp
    LaunchedEffect(status) {
        // A finished message stays a few seconds, then the group is quiet again.
        if (status is BackupStatus.Done || status is BackupStatus.Failed) {
            kotlinx.coroutines.delay(6_000)
            app.backup.clearStatus()
        }
    }
    when (status) {
        is BackupStatus.Working -> Column(Modifier.padding(start = 62.dp, end = 16.dp, bottom = 14.dp)) {
            Text(
                text = status.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape))
        }
        is BackupStatus.Done, is BackupStatus.Failed -> {
            val error = status is BackupStatus.Failed
            Text(
                text = if (status is BackupStatus.Done) status.message else (status as BackupStatus.Failed).message,
                style = MaterialTheme.typography.bodySmall,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 62.dp, end = 16.dp, bottom = 12.dp)
            )
        }
        BackupStatus.Idle -> Unit
    }
}

/** "Today, 2:32 PM" or "Oct 3, 09:10", in the phone's 12- or 24-hour clock. */
internal fun formatBackupTime(context: Context, ms: Long): String {
    if (ms <= 0) return ""
    val time = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(ms))
    return "${formatDate(ms)}, $time"
}
