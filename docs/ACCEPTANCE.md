# CarePill Task 17 验收记录

验收时间：2026-08-21（Asia/Shanghai）
执行环境：`Medium_Phone_API_36.1` AVD，模型 `sdk_gphone64_arm64`，Android 16 / API 36，指纹 `google/sdk_gphone64_arm64/emu64a:16/BP41.250916.009.A1/14246511:user/release-keys`。

状态只代表实际执行的检查。`Not run` 不是通过，也不代表功能不存在。

## 交付 APK 与签名

| 检查 | 结果 | 证据 |
| --- | --- | --- |
| 本地 release 密钥 | Pass | 在被 Git 忽略的 `local-signing/carepill-release.jks` 创建 RSA 4096 位、10000 天（约 27 年）密钥，别名 `carepill`。根目录被忽略的 `keystore.properties` 由现有严格解析器读取；二者权限为 0600。`local-signing/README.md` 说明丢失密钥将无法覆盖升级。密码未写入文档、Git 或本记录。 |
| `scripts/check-release.sh` | Pass | 以 `LC_ALL=C` 运行；完成 `clean`、`testDebugUnitTest`、`lintRelease`、`assembleRelease` 和 SDK `apksigner` 验签。初次默认 locale 使宿主 `shasum` 崩溃，未将该次当作通过；中性 locale 重跑完成。 |
| APK 路径与版本 | Pass | `dist/CarePill-1.0.0.apk`；包名 `com.carepill.family`，`versionCode=1`，`versionName=1.0.0`。 |
| APK SHA-256 | Pass | `d47edc2d661fa49a9615889bb20ccf20f788e6093054b09b50a45548b35df67c`。 |
| 签名证书 SHA-256 | Pass | `35f628a5504d066eb63852e23b466b01d43b8c0a30083adfeb85126e3fe5c3a1`。SDK `apksigner` 验证 v2 签名和 1 个签名者。 |
| 交付副本一致性 | Pass | `app/build/outputs/apk/release/app-release.apk` 与 `dist/CarePill-1.0.0.apk` 的 SHA-256 相同，且 `cmp` 成功。 |
| 已安装 APK 身份 | Pass | 从模拟器拉回的 `base.apk` 与 `dist/CarePill-1.0.0.apk` 字节一致（均为上述 SHA-256），并由 SDK `apksigner` 验证为相同证书。 |

`dist/`、`artifacts/` 通过本工作树的本地 Git exclude 忽略；密钥目录和 `keystore.properties` 由项目 `.gitignore` 忽略。它们均未加入提交。

## 自动化验证

| 检查 | 结果 | 实际结果 |
| --- | --- | --- |
| `testDebugUnitTest` | Pass | 134 tests，0 failures，0 errors。 |
| `lintRelease` | Pass | `BUILD SUCCESSFUL`；报告位于 `app/build/reports/lint-results-release.html`。 |
| release guard | Pass | `BUILD SUCCESSFUL`，84 actionable tasks（82 executed，2 up-to-date）。 |
| `connectedDebugAndroidTest` | Pass | 40 tests，40 passed，0 failed，0 skipped，运行目标为 `Medium_Phone_API_36.1(AVD) - 16`。 |
| 无网络权限 | Pass | `app/src/main/AndroidManifest.xml` 中未找到 `android.permission.INTERNET`。 |
| Room schema | Pass | instrumentation APK 含 `assets/com.carepill.family.data.local.CarePillDatabase/1.json`；release APK 不打包测试 schema（预期）。 |
| 提醒音频 | Pass | 源资源 `app/src/main/res/raw/carepill_alarm.ogg` 存在，`AlarmSoundPlayer` 使用 `R.raw.carepill_alarm` 和 alarm audio usage。 |

首次完整连接运行曾得到 26/40 通过、14 项失败。经聚焦复现后，均为测试容器/fixture/语义选择器问题，而非已证实的产品行为缺陷：Activity 路由测试被真实首次权限引导阻挡；Home 名称选择器同时命中 hero 与计划卡；提醒 fixture 保持默认加载态；备份门控测试把真实 Room/IO 工作放进了 `runTest` 虚拟时间等待；大字体断言未限定具体语义节点。测试侧增加了仅 debug、非 exported 的 `TestMainActivity` 及 `CarePillApp` 起始路由 seam，不存在可由外部 Intent 利用的绕过路径；其余修复均为 fixture 或唯一语义选择器调整。聚焦组分别 5/5、10/10 通过，随后完整运行 40/40 通过。大字体测试仍实际打开并截取“归档成员？”对话框。

## 模拟器安装、更新与手动冒烟

| 场景 | 结果 | 实际观察 |
| --- | --- | --- |
| 无窗口启动 | Pass | 使用 `-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot-save` 启动既有 AVD；未使用 wipe 参数；`sys.boot_completed=1`。 |
| signed Release 安装与启动 | Pass | `adb install dist/CarePill-1.0.0.apk` 成功；`dumpsys package` 显示版本 1.0.0、`apkSigningVersion=2`。 |
| 首次权限引导 | Pass | 实测通知拒绝后仍显示重新请求入口，随后授予成功；从应用进入系统“Alarms & reminders”页面并开启精确闹钟；最后到达 Home。 |
| Home、记录、设置、备份 UI | Pass | 实测 Home 启动、空状态、计划编辑、Records 月份/统计与 Settings 权限、成员、导出/恢复入口及健康数据隐私提示。 |
| 日计划、多时间与成员 | Partial | 实测创建成员 Alice、日计划 VitaminC 和 08:00/09:00 两个提醒时间。第二成员、MWF 周计划和备注字段未可靠完成，故不声称通过。 |
| Home 排序 | Partial | Home 显示“下一次提醒”卡；未覆盖两个计划之间的排序。 |
| 暂停今日 | Partial | 开关实际变为 checked。按当前规则，今日记录可为 `PAUSED_TODAY`，同时可生成次日的 `SCHEDULED` 记录，Home 的“下一次提醒”应指向下一次发生时间；因此这不是产品失败。现有 UI 证据未清楚显示相对日期，未将日期映射声明为已验证。 |
| 同签名覆盖安装 | Pass | 此前对含 Alice 临时样例数据的安装执行 `adb install -r dist/CarePill-1.0.0.apk` 成功，随后 UIAutomator 观察到 Alice 仍在。这仅是一次原地覆盖观察，不是卸载重装、备份恢复或持久化保证。随后连接测试运行器为安装 debug 测试包移除了该目标，Alice 临时样例数据因此丢失。 |
| 异签名覆盖安装 | Pass | 用 `/tmp` 临时不同密钥重签副本后，`adb install -r` 返回预期 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`。临时 keystore 与 APK 已删除，未记录密码。 |
| 真实提醒、铃声、30 分钟到期、延后、重启、时区、静音、勿扰、锁屏、划掉应用、备份恢复、卸载重装 | Not run | 未以加速测试缝或不安全的系统设置修改伪造这些结果；未改主机时区。没有有效的备份恢复或卸载重装验证；测试运行器造成的样例数据移除不构成该场景的证据。 |
| Redmi Note 14 Pro / 非小米真机 | Not run | 本次没有该真机；不作 Redmi 结果或厂商设置路径声明。 |

忽略的本地证据（不提交）：`artifacts/acceptance/` 包含首次启动、权限、表单、Home、Records、Settings 的 UIAutomator XML 和截图，以及已安装 APK 副本。

## 结论与限制

APK 是可验签的本地签名 Release，安装、同签名原地覆盖与异签名拒绝边界均已实际验证；自动化验证现为 unit 134/134、connected 40/40、lint 与 release guard 通过。手动验收仍受限于未覆盖的真实提醒/系统情景、备份恢复和卸载重装；没有 Redmi Note 14 Pro 真机、GitHub Release 或 Google Play/Android 开发者验证结果。本记录不对这些未运行项作通过声明。
