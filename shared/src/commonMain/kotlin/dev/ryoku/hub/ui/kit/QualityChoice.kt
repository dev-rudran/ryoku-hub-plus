package dev.ryoku.hub.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The Format choices from the Downloads card in Super+K. */
@Composable
internal fun QualityChoice(options: LinkOptions, dismiss: () -> Unit, enabled: Boolean, download: (LinkChoice) -> Unit) {
    var chosen by remember(options) { mutableIntStateOf(0) }
    AlertDialog(onDismissRequest = dismiss, shape = form.shape(form.dialog),
        title = { Text(options.title.ifBlank { "Choose a quality" }, style = type.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                if (options.detail.isNotBlank()) Text(options.detail, Modifier.padding(bottom = 10.dp), style = type.bodyMedium,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).selectableGroup()) {
                    options.choices.forEachIndexed { index, choice ->
                        Row(Modifier.fillMaxWidth().clip(form.action)
                            .selectable(index == chosen, role = Role.RadioButton) { chosen = index }
                            .heightIn(min = 48.dp).padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RadioButton(index == chosen, null)
                            Text(choice.name, Modifier.weight(1f), style = type.bodyLarge, color = colors.onSurface)
                            if (choice.size > 0) Text(downloadSize(choice.size), style = type.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } },
        confirmButton = { Button({ download(options.choices[chosen]) }, enabled = enabled, shape = form.action) { Text("Download") } })
}

internal val LinkChoice.name get() = when (kind) {
    LinkKind.Best -> if (label.isBlank()) "Best" else "Best ($label)"
    LinkKind.Video -> label.ifBlank { "Video" }
    LinkKind.Audio -> if (label.isBlank()) "Audio only" else "Audio only ($label)"
}

internal fun downloadSize(bytes: Long) =
    if (bytes < 1L shl 30) fileSize(bytes) else "${bytes shr 30}.${(bytes and ((1L shl 30) - 1)) * 10 shr 30} GB"
