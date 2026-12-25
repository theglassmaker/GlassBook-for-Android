package com.glassbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Before signing in from Settings: what signing in does, in three lines, then
 * Google's own screens.
 */
@Composable
internal fun SyncIntroSheet(signingIn: Boolean, error: String?, onSignIn: () -> Unit, onDismiss: () -> Unit) {
    SheetPanel(onDismiss = onDismiss, title = tr("Sync with Google")) { c, _ ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SyncLine(Icons.Outlined.Sync, tr("Your library everywhere"), tr("Where you are, bookmarks and collections, on every phone and on your TV."), c)
            SyncLine(Icons.Outlined.CloudUpload, tr("Your books in your Drive, if you like"), tr("In a GlassBook folder. Another phone or your TV plays them from there."), c)
            SyncLine(Icons.Outlined.Lock, tr("Only in your account"), tr("There's no GlassBook server. It only sees what it puts in your Drive."), c)
            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            PanelButtons {
                PanelButton(tr("Sign in with Google"), c, Modifier.weight(1f), fill = c.accent, busy = signingIn, onClick = onSignIn)
            }
        }
    }
}

@Composable
private fun SyncLine(icon: ImageVector, title: String, detail: String, c: TrayColors) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(c.tile)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = c.ink)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
}
