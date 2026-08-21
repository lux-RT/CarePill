# CarePill 发布前测试矩阵

状态只记录实际执行结果：`Pass`、`Fail` 或 `Not run`。2026-08-21 已在
`Medium_Phone_API_36.1` 模拟器（`sdk_gphone64_arm64`、Android 16 / API 36）
执行有限的安装、权限和覆盖升级验证；其余未实际执行的设备情景保持 `Not run`。

通用命令：

```sh
./gradlew clean testDebugUnitTest lintRelease assembleDebug
./gradlew connectedDebugAndroidTest
```

| 目标 | 安装 | 权限拒绝/授予 | 划掉应用 | 锁屏 | 静音 | 勿扰 | 延后 | 到期 | 重启 | 时区 | 备份 | 恢复 | 升级 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| API 26 模拟器 | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run |
| API 31 模拟器 | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run |
| API 33 模拟器 | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run |
| API 34 模拟器 | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run |
| API 36 模拟器（Medium_Phone_API_36.1） | Pass | Pass | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Pass |
| Redmi Note 14 Pro | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run |
| 非小米 Android 设备 | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run | Not run |

## 手动步骤

对每个实际目标记录型号、Android API、日期和结果：从 Release APK 安装；分别拒绝再授予通知、精确闹钟和全屏提醒；创建提醒后划掉应用；在锁屏、静音和勿扰模式下等待；测试 5/10 分钟延后与过期；重启设备并改变时区；导出、卸载前保存、重装后恢复备份；最后从上一版本覆盖升级并确认计划与记录仍在。

连接设备后先执行：

```sh
adb devices
./gradlew connectedDebugAndroidTest
```

只有对应设备上的测试和手动步骤实际完成后，才将该行/列从 `Not run` 改为 `Pass` 或 `Fail`，并附上失败复现步骤。API 36 的 `Pass` 仅表示：签名 Release 安装成功；通知权限拒绝后可再次请求且随后授予，精确闹钟在系统页面开启；一次同签名 `adb install -r` 原地覆盖成功，且当时实际创建的临时 Alice 样例成员仍在。该样例后来被连接测试运行器卸载目标以安装 debug 测试包时移除，因此这不代表卸载重装、备份恢复或数据保留保证。它也不代表锁屏、静音、勿扰、重启、时区或任何 Redmi 设备结果。
