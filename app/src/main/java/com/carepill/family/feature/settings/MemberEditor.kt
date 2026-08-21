package com.carepill.family.feature.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/** Small reusable member creation contract; member archive remains owned by settings. */
@Composable
fun MemberEditor(
    onDismiss: () -> Unit,
    onCreated: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增成员") },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("成员姓名") }, singleLine = true)
        },
        confirmButton = {
            TextButton(onClick = { if (name.trim().isNotEmpty()) onCreated(name.trim()) }, modifier = androidx.compose.ui.Modifier.heightIn(min = 48.dp)) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = androidx.compose.ui.Modifier.heightIn(min = 48.dp)) { Text("取消") } },
    )
}
