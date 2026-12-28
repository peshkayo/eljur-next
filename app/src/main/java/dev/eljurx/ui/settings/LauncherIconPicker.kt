package dev.eljurx.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap

@Composable
internal fun LauncherIconPicker() {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(LauncherIcon.current(context)) }
    var error by remember { mutableStateOf(false) }
    Text("Иконка приложения", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LauncherIcon.entries.forEach { icon ->
            val shape = MaterialTheme.shapes.medium
            val preview = remember(context, icon) {
                requireNotNull(ContextCompat.getDrawable(context, icon.resource)).toBitmap(144, 144).asImageBitmap()
            }
            Column(
                modifier = Modifier.clip(shape)
                    .then(
                        if (selected == icon) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                        else Modifier
                    )
                    .selectable(
                        selected = selected == icon,
                        role = Role.RadioButton,
                        onClick = {
                            error = runCatching { icon.apply(context) }.isFailure
                            selected = LauncherIcon.current(context)
                        },
                    )
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Image(preview, contentDescription = null, modifier = Modifier.size(60.dp))
                Text(icon.title, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    Text(
        if (error) "Не удалось сменить иконку. Попробуйте ещё раз."
        else "Android может вернуть вас на рабочий стол. Откройте приложение снова, если оно закрылось.",
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
