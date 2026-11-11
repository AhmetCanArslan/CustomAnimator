package com.arslan.customanimator

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.utils.BackupManager
import com.arslan.customanimator.utils.BackupSection

@Composable
internal fun RestoreBackupSheet(
    backup: BackupManager.Backup,
    onRestore: (Set<BackupSection>) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember(backup) { mutableStateOf(backup.sections.toSet()) }
    PickerSheet(
        title = stringResource(R.string.restore_choose_title),
        subtitle = stringResource(R.string.restore_choose_subtitle),
        onDismiss = onDismiss
    ) {
        items(backup.sections, key = { it.name }) { section ->
            val checked = section in selected
            PickerRow(
                title = stringResource(section.title),
                subtitle = stringResource(section.description),
                onClick = { selected = if (checked) selected - section else selected + section },
                selected = checked,
                leading = { Checkbox(checked = checked, onCheckedChange = null) }
            )
        }
        item(key = "restore") {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { onRestore(selected) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shapes = ButtonDefaults.shapes()
            ) {
                Text(text = stringResource(R.string.restore_selected), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
