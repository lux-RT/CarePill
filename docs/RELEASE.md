# CarePill Release 流程

CarePill 当前采用 GitHub Release 附件的有限分发方式，不发布到 Google Play。包名 `com.carepill.family`、`versionCode=1`、`versionName=1.0.0` 和发布签名必须保持稳定；后续版本要使用同一签名，才能覆盖升级并保留本地数据。

## 创建并保存发布密钥

在项目目录外的安全位置执行 `keytool`，使用交互式密码输入；不要把密码写进命令历史或日志：

```sh
keytool -genkeypair -v \
  -keystore /secure/path/carepill-release.jks \
  -alias carepill-release \
  -keyalg RSA -keysize 4096 -validity 10000
```

将 keystore 和密码保存在离线、受控的密码管理/备份位置，至少做两份加密备份并验证可以读取。密钥丢失将无法发布可覆盖安装的更新；不要把 `.jks`、密码或 `keystore.properties` 提交到 Git。

## 配置与构建

复制示例文件到项目根目录并填写四项本地配置：

```sh
cp keystore.properties.example keystore.properties
```

`storeFile` 可写项目根目录的相对路径或绝对路径；其余三项为 keystore 密码、别名和 key 密码。然后运行 guard：

```sh
bash scripts/check-release.sh
```

配置文件使用严格的唯一格式：允许空行和以 `#` 开头的注释；每个非空行必须是四个精确键之一（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`）加首个 `=` 分隔符，四个键各出现一次且值非空。未知键、重复键、缺少 `=`、缺少键或空白值都会使 Gradle 配置失败。值取首个 `=` 之后的全部内容，因此密码中的后续 `=` 和空格会保留；不要在值前后添加意外空格。`storeFile` 相对路径以项目根为基准，并且必须指向现有普通文件。

guard 只在 Gradle 前检查 `keystore.properties` 存在，然后运行 clean、单元测试、`lintRelease` 和 `assembleRelease`，检查 APK 存在，使用 Android SDK `apksigner` 验签，成功后才打印 SHA-256。文件不存在时会在 Gradle 之前输出 `Missing keystore.properties`；文件存在但格式无效时由 Gradle 拒绝。没有本地 keystore 时的 unsigned 开发构建不属于交付物。

## 发布到 GitHub

1. 确认 `versionName`、`versionCode`、包名和签名与上一个版本的升级策略一致；同一版本内容不要覆盖后重新上传。
2. 创建与版本匹配的 Git tag（例如 `v1.0.0`），再在 GitHub 建立对应 Release。
3. 将未改动的 APK 作为 Release asset 上传，建议命名 `CarePill-1.0.0.apk`，同时发布 guard 输出的 SHA-256（例如 `SHA256SUMS` 或 Release 正文）。
4. 下载 Release asset 后重新计算 SHA-256，与本地值一致才交付用户。

公开仓库的用户可从 Release 页面下载 APK；仓库源码本身不等于发行版。私有仓库需要 GitHub 访问权限。不要把 keystore、密码、`keystore.properties` 或未验签的构建产物上传到 GitHub。

## 签名与后续 Android 开发者验证

可用以下命令独立检查 APK 签名（路径按本机 SDK 调整）：

```sh
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

记录证书摘要并随发布记录保存。未来若准备 Android 开发者验证或改用其他分发渠道，应继续使用相同包名和签名，并另行满足当时渠道的验证与隐私要求；本项目当前不宣称已完成 Google Play 发布或开发者验证。
