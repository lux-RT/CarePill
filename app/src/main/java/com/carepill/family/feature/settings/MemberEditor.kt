package com.carepill.family.feature.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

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
            TextButton(onClick = { if (name.trim().isNotEmpty()) onCreated(name.trim()) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
