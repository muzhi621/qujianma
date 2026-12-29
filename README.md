# 取件助手（qujianma）

小米手机用的取件码桌面小部件：自动从**短信**和**App 通知**中识别菜鸟驿站、丰巢/兔喜、拼多多、淘宝、京东的取件码，汇总到桌面小部件，取件后点击条目即可**置灰核销**。

> 个人自用项目，**不联网、不上传数据、不申请短信发送权限**；通过 GitHub Actions 自动构建，APK 发布在 [Releases](../../releases)。

## 特性

- **双通道识别**：`SmsReceiver` 接收系统短信广播 + `NotificationListenerService` 读取电商 App 通知，统一进入同一个解析引擎去重。
- **可回归的解析引擎**：`PickupParser` 为纯 JVM 正则规则引擎（引导词优先 + 通用格式兜底 + 负向关键词过滤），不依赖 Android SDK，`src/test` 下可直接单元测试。
- **核销状态机**：待取 → 已取（点击条目），置灰打勾并持久化；支持恢复为待取、删除；再次收到同码同驿站短信时只补全驿站信息，不覆盖已核销状态。
- **浅色时间线小部件**：4×2 时间线（4 行槽位）与 2×2 紧凑（3 行槽位）两种尺寸，浅色卡片、进度徽章、翻页、点击置灰、点击标题进 App；事件驱动刷新，不依赖系统 30 分钟轮询。
- **零第三方数据库依赖**：直接使用 Framework `SQLiteOpenHelper` + WAL，**单进程**共享同一连接；**不保存原始短信正文**。
- **纯标准 AppWidget**：不携带 `miuiWidget` 等小米平台元数据、不声明独立进程，保证在 HyperOS 桌面「添加小部件 → 全部」里可见可添加。

## 仓库结构

```
.
├── .github/workflows/android-release.yml   # CI：单测 → 构建 Debug/正式签名 Release APK → 打 tag 自动发 Release
├── .github/workflows/android-emulator-smoke.yml  # 手动触发：模拟器安装并启动，抓崩溃堆栈
├── PickupWidget/                           # Android 工程（AGP 8.13.2 / Gradle 8.13 / Kotlin 2.3.21）
│   ├── app/src/main/java/com/example/pickupwidget/
│   │   ├── parser/PickupParser.kt          # 解析引擎（纯 JVM）
│   │   ├── data/                           # SQLite 存储与进程内单例
│   │   ├── system/                         # 短信广播、通知监听、统一入库口
│   │   ├── ui/                             # 浅色主界面
│   │   └── widget/                         # RemoteViews 渲染、刷新、Provider
│   ├── app/src/main/res/                   # 布局 / 颜色 / 抽屉 / 小部件元数据
│   └── app/src/test/                       # 解析引擎单元测试
└── docs/                                   # 可行性方案、平台限制与需求确认文档
```

## 安装（小米 / HyperOS）

1. 打开 [Releases](../../releases)，下载最新 `qujianma-<tag>.apk`（正式签名自用包；若该版本回退为调试签名，文件名会带 `-debug`）。
2. 系统提示「未知来源应用」时允许安装；MIUI/HyperOS 可能提示安全风险，选择继续安装。
   - **从 v0.1.0（debug 签名）升级**：签名证书不同会提示安装冲突，请先卸载旧版（会清空本地取件码记录）再装新版；之后同一签名的版本可直接覆盖升级。
3. 打开 App，按首页两个按钮依次授权：
   - **短信识别**：授予 `READ_SMS` / `RECEIVE_SMS`。若系统拦截，去「设置 → 应用设置 → 应用管理 → 取件助手 → 权限管理 → 其他权限」手动打开。
   - **通知识别**：在「通知使用权」列表里找到「取件助手·通知识别」并打开。
4. 建议同时开启「自启动」与「省电策略：无限制」，否则息屏后短信广播/通知回调可能延迟。
5. 添加小部件：**双指捏合桌面（或长按桌面空白处）→ 添加小部件 → 滑到「全部 / 安卓小部件」→ 取件助手**：
   - `取件助手·时间线`：4×2，显示 4 条取件码，带翻页。
   - `取件助手·紧凑`：2×2，显示 3 条取件码。
   - 如果列表中看不到：确认装的是 v0.3.0 及以上（旧版带 `miuiWidget` 元数据，HyperOS 会把它当需审核的小米平台小部件而不显示），卸载旧版重装后重启桌面。

首次授予短信权限后会自动补扫最近 200 条收件箱短信，把历史取件码导入列表。

## 使用

- **核销**：点击小部件条目（或主界面「标记已取」），条目变灰并打勾，状态持久化；再次点击可恢复为待取。
- **翻页**：小部件底部 `‹ 1/3 ›`。
- **手动添加**：主界面「手动添加」可录入短信里没识别到的取件码。

## 构建

### GitHub Actions（推荐）

推送到 `main` 会自动跑单元测试并构建 Debug APK（产物在 Actions 的 `qujianma-apk` artifact 中）。发布 Release 有两种方式：

- 推送版本标签：`git tag v0.1.0 && git push origin v0.1.0`，自动创建 Release 并上传 APK。
- 手动触发：Actions → `Android CI & Release` → Run workflow，填写 `release_tag`（如 `v0.1.0`）。

### 正式签名

Release 包使用项目自签名证书（RSA 2048 / PKCS12，别名 `qujianma`，SHA-256：`EB:31:51:33:3A:1E:4A:8D:3B:11:0B:B7:D0:C9:8B:63:71:0B:59:DE:8B:31:14:36:65:6A:8C:FB:44:71:08:38`，有效期 30 年）。密钥文件与口令保存在本机 `signing/`（已 gitignore）并通过 GitHub Secrets 注入 CI：

| Secret | 含义 |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | `qujianma-release.p12` 的 Base64 |
| `RELEASE_KEYSTORE_PASSWORD` | 密钥库口令 |
| `RELEASE_KEY_ALIAS` | `qujianma` |
| `RELEASE_KEY_PASSWORD` | 密钥口令 |

缺少上述 Secrets 时（例如 fork 提交的 PR）release 构建回退为未签名，不影响 Debug 构建与单元测试。CI 会用 `apksigner verify --verbose --print-certs` 校验签名后才发布。

### 本地构建

需要 JDK 17 与 Android SDK（含 `platforms;android-36`）。仓库未提交 `gradlew` 脚本，直接用本机 Gradle 8.13：

```bash
cd PickupWidget
gradle :app:testDebugUnitTest     # 解析引擎单元测试
gradle :app:assembleDebug         # 产物：app/build/outputs/apk/debug/app-debug.apk
# 本地出正式签名包：先设置环境变量 RELEASE_KEYSTORE_PATH / RELEASE_KEYSTORE_PASSWORD / RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD
gradle :app:assembleRelease       # 产物：app/build/outputs/apk/release/app-release.apk
```

如需固定版本，可先执行 `gradle wrapper --gradle-version 8.13` 生成 wrapper 后再用 `./gradlew`。

## 能力边界（务必了解）

1. **核销只是本地置灰**：菜鸟驿站、丰巢、拼多多/淘宝/京东没有面向个人开放的核销或物流轨迹接口，本应用不会、也无法同步驿站系统；已取的判定只来自你的点击。
2. **不能上架应用商店**：Google Play 要求 `READ_SMS` 仅授予默认短信/助理应用，小米《短信权限使用及申请标准》的可申请场景不含「取件码识别」。本项目定位为自用侧载。
3. **进不了负一屏小部件中心**：负一屏只展示经小米审核上架的小部件。给本地侧载 APK 加 `miuiWidget=true` 并不会让它出现，反而会被 HyperOS 当成"待下发的平台小部件"从桌面的可添加列表里隐藏（v0.2.0 中"无法添加桌面小部件"就是这个原因，v0.3.0 已移除这些元数据）。自用阶段只能从桌面的「添加小部件 → 全部」添加。
4. **识别规则是通用模板**：`PickupParser` 当前规则用于跑通链路，未用真实短信样本校准；识别不准时请提供脱敏样本（保留取件码与固定文案，手机号/姓名/地址/单号改为 `***`）以补规则。
5. **自签名证书**：Release APK 使用项目自签名证书（非应用商店、非调试签名）。v0.1.0 是 debug 签名，与新包证书不同，首次换签需卸载旧版；此后同密钥可直接覆盖升级。
6. **崩溃取证**：应用内置崩溃兜底——启动异常时会把机型/系统/版本号与堆栈直接显示在屏幕上并复制到剪贴板（同时写入应用私有目录 `files/last_crash.txt`），不联网、不上传；正常启动不显示。

## 开发状态

- 已实现：解析引擎 + 单测、SQLite 存储、短信/通知双通道、浅色主界面、两种尺寸浅色小部件、CI 构建与发布。
- 当前版本：v0.3.0（浅色 UI + 标准 AppWidget 修复不可添加）。
- 待验证：真机（HyperOS）上的短信/通知回调、桌面小部件交互与刷新、浅色界面观感。
- 待补充：基于真实脱敏样本的规则集与回归用例。
