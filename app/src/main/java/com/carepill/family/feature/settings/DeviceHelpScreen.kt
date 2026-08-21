package com.carepill.family.feature.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DeviceHelpScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vendor = Build.MANUFACTURER.lowercase()
    val xiaomiLike = vendor.contains("xiaomi") || vendor.contains("redmi") || vendor.contains("poco")
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("返回") }
        Text("提醒不响怎么办", style = MaterialTheme.typography.headlineSmall)
        Text("请先确认通知、精确闹钟和电池后台运行权限均已允许，并检查系统是否处于静音或勿扰模式。")
        Text("不同 Android 版本和厂商的设置名称可能不同，请以设备上实际显示的选项为准。")
        if (xiaomiLike) {
            Text("Redmi/Xiaomi 提示：如果设备设置中提供这些选项，请检查通知、闹钟与提醒、自动启动和电池限制；如果没有某个选项，请跳过，不要按不存在的路径操作。")
        }
    }
}
