# 江渡 · 三国杀十周年 Steam 安卓登录器

如果你平时用 **Steam 账号** 玩《三国杀十周年 / 一将成名》，江渡可以让你在安卓手机上用同一个账号进入网页版。打开 App，在 Steam 官方页面完成授权，就能横屏加载游戏。游戏内容由游卡网站在线提供。

## [下载江渡 v1.2.0 安卓安装包（APK）](https://github.com/saya22233/Jiangdu-Android/raw/refs/heads/main/downloads/Jiangdu-1.2.0.apk)

Android 8.0 及以上 · 约 105 KB · Steam 渠道测试版 · [SHA-256 校验值](downloads/Jiangdu-1.2.0.apk.sha256)

手机上点击上方链接下载 `Jiangdu-1.2.0.apk`，下载完成后打开文件安装。游戏资源会在登录后联网加载。

**[反馈 Bug](https://github.com/saya22233/Jiangdu-Android/issues/new?template=bug_report.yml)**　·　[查看已有问题](https://github.com/saya22233/Jiangdu-Android/issues)　·　[致谢与项目来源](#致谢与项目来源)　·　[源码与构建](#源码与构建)　·　[许可与署名](NOTICE.md)

## [下载江渡 1.3.0-test.1 测试版（APK）](https://github.com/saya22233/Jiangdu-Android/raw/refs/heads/main/downloads/Jiangdu-1.3.0-test.1.apk)

独立测试包名与签名，可与旧版共存，不继承旧版登录状态。真实登录兼容性及性能改善尚待充分验证；本仓库源码尚未同步此测试版。

## 手机横屏效果

[![《三国杀十周年》游戏大厅在安卓手机上的横屏截图](docs/game-lobby.png)](docs/game-lobby.png)

*玩家提供的游戏大厅原图，点击可查看大图。游戏画面由游卡网页加载。*

## 登录与账号管理

<p align="center">
  <img src="docs/home.png" width="300" alt="江渡登录首页">
  <img src="docs/accounts.png" width="300" alt="账号管理界面，使用示例账号">
</p>

- **多账号快捷登录**　给不同账号添加备注，切换时分别保留网页登录状态。会话失效后，仍需通过 Steam 验证。
- **弱网重连**　网络恢复后，先等待游戏自行恢复，必要时再尝试重新登录。能否回到原牌局取决于服务器和剩余重连时间。
- **横屏显示**　在游戏中按返回键，可在 16∶9 和铺满屏幕之间切换。

适用于 Android 8.0 及以上设备，仅支持 Steam 渠道。江渡是非官方工具，与游卡、Valve 和上游项目均无隶属关系。详见[测试范围](#隐私权限与验证范围)。

## 致谢与项目来源

感谢 [@Clarrycy（暗鹊）](https://github.com/Clarrycy) 编写并公开 [《锦囊妙计》中的《统一登录器》](https://github.com/Clarrycy/jinnangmiaoji/blob/83e905b11f1752015c3e15a42157ebc9d8bbad91/jinnangdai/payload/unified-login.user.js)，也感谢 [@softbad123](https://github.com/softbad123) 在原作基础上整理、扩展和维护 [《三国杀一将成名 · 多渠道网页登录器》](https://github.com/softbad123/sanguosha-channel-login)。

江渡的 Steam 授权和进入游戏的流程改编自 **softbad123 的 [v1.5.0](https://github.com/softbad123/sanguosha-channel-login/tree/v1.5.0)**。安卓端另行实现了手机界面、账号隔离和断线恢复。详见 [原始文件、许可证与改动说明](NOTICE.md)。

## 反馈 Bug

遇到登录失败、切换账号异常、断线后无法恢复或画面显示不全，欢迎在 **[江渡的 GitHub Issues](https://github.com/saya22233/Jiangdu-Android/issues)** 反馈。已有相同问题时可以直接补充情况，也可以 [填写中文 Bug 反馈表](https://github.com/saya22233/Jiangdu-Android/issues/new?template=bug_report.yml)。

请写明手机型号、Android 版本、江渡版本，以及做了什么、预期看到什么、实际发生了什么。遇到断线问题时，请补充当时用的是 Wi-Fi 还是移动数据、是否切换过网络。

> **这里的反馈对所有人公开。** 请勿上传密码、验证码、二维码、Cookie、令牌或完整的登录链接。提交截图或诊断信息前，请遮住账号、昵称和其他个人信息。

## 安装及账号管理

1. [下载并安装 v1.2.0](https://github.com/saya22233/Jiangdu-Android/raw/refs/heads/main/downloads/Jiangdu-1.2.0.apk)。可覆盖使用同一签名的旧版本。旧版的网页数据沿用「默认账号」，不用先清除数据。
2. 首页点击「使用 Steam 登录」。在 Steam 官方页面授权，如需确认令牌，切换到 Steam 应用完成确认后返回。游卡返回有效登录结果后，应用会把这个游戏账号与当前备注关联。
3. 使用另一账号时点「添加账号」，只写方便辨认的本地备注，然后用对应的 Steam 账号登录。不要在备注里填写密码、验证码等敏感内容。
4. 在「切换账号」中点「快捷登录」即可使用对应网页会话发起新的官方授权。点「选用」只切换首页默认选项。Steam 仍可能要求输入密码或进行令牌确认。退出游戏回首页不会主动退出该网页会话。
5. 「管理」可改备注、单独清除登录数据或移除新增账号。默认账号可以清除或改名。清除后，下次可重新关联。移除仅影响本机，部分缓存需等待下次冷启动由浏览器内核清理，不会注销 Steam 或游戏账号。

多账号依赖系统 WebView 支持 [独立浏览器配置](https://developer.android.com/reference/androidx/webkit/WebViewCompat#setProfile(android.webkit.WebView,java.lang.String))。若内核不支持，请先更新 Android System WebView 或 Chrome 并重启江渡。默认账号仍可使用，不会把其他账号自动切换到默认账号。一次只运行一个游戏页面。

## 断线与恢复

- 首次登录时若没有网络，应用会等待网络恢复。遇到临时连接故障或 502、503、504 等网关错误，按 2、4、8 秒间隔最多自动重试三次。每次为同一账号重新发起官方授权，不重放密码、表单或旧登录结果。可点「取消」返回首页。
- 对局时先保留原游戏页，通知网页网络变化。若设备断网且最后一条已建立的长连接异常中断，恢复网络后给游戏 15 秒自行恢复。已重连则停止倒计时，仍未恢复会尝试用当前账号重新登录。倒计时期间点「取消」可保留页面。后台不会自动打开新登录页。
- 只有切网或单独的连接异常，无法确认牌局已断开时，应用保留页面并给出手动重连提示。也可按系统返回键，选择「重新连接」。确认后会关闭旧网页。能否回到原牌局取决于游戏服务器和剩余的重连时间。网络恢复、连接建立及登录成功均不代表已回到原牌局。
- Steam 取消授权、证书错误、账号不匹配不会自动重试。若 Steam 会话失效，按官方提示验证。授权等待上限为 12 分钟。若游卡已返回登录结果而应用在后台，结果只在内存中短暂等待，超过 60 秒需重新授权。

## 隐私、权限与验证范围

- 仅声明 INTERNET 和 ACCESS_NETWORK_STATE，用于加载网站和监听系统网络变化。游戏页仅观察连接的建立与关闭事件，不读取对局通信内容。游戏资源、网络协议及牌局状态由网站管理。
- 每个账号使用独立的网页 Cookie 和网站存储，网站可能保留登录状态。应用不另存密码、验证码或 Steam 授权令牌。应用本机记录备注、独立配置 ID、上次选择、显示比例以及用于核对返回账号的加盐摘要。网页会话有效时，能解锁手机的人可能直接进入账号，共用设备请及时清除。
- 诊断信息需手动点「复制诊断」，不会自动上传。请勿分享登录地址、验证码或二维码。
- 已在 Robolectric Android 15 测试环境中用模拟的 WebView 和网络事件验证界面、账号选择、身份校验与重连逻辑，并运行 Node 和 Java 逻辑测试。游戏大厅截图由玩家提供，登录页与账号管理预览使用示例账号。项目尚未完成真实 Steam 授权、多账号会话持久化及断线后返回原牌局的端到端测试。
- 横屏时按返回键可切换 16∶9 与铺满屏幕。不支持其他渠道，未适配语音、文件上传及支付。

## 源码与构建

安卓端只适配 Steam 渠道。打包时保留 [上游署名](app/src/main/assets/NOTICE.txt)、[Apache License 2.0](app/src/main/assets/LICENSE-Apache-2.0.txt) 与 [MIT License](app/src/main/assets/LICENSE-MIT.txt)。各部分的来源见 [NOTICE.md](NOTICE.md)。

- `MainActivity.java` 实现界面、授权页、横屏和游戏交接。
- `SteamFlow.java` 负责授权状态与单次回调校验。
- `Exchange.java` 负责 HTTPS 请求和游戏返回信息校验。
- `handoff.js` 在指定的游戏页面协调游戏初始化时机。
- `RiverView.java` 用原生 Canvas 绘制首页。
- `AccountBook.java` 与 `Profiles.java` 管理本地备注、身份核对及独立 WebView 配置。
- `NetworkWatch.java` 监听系统默认网络变化，过滤快速切网产生的短暂中断。

Windows 使用 PowerShell 7、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `JAVA_HOME` 与 `ANDROID_HOME` 后，在解压后的源码根目录运行以下命令。构建脚本从 Google Maven 下载并核验 AndroidX WebKit 1.10.0。可用 `-WebKit` 指定本地 AAR。

首页提供的 APK 已包含上游登录器使用的渠道参数，玩家无需自行配置。公开源码通过环境变量读取该参数，以下命令只构建**离线测试包**，示例参数不能用于真实登录。参数会编译进 APK，任何人都可以从安装包中读取。切勿将 Steam 密码、验证码、令牌或服务端密钥填入这里。

```powershell
$env:JIANGDU_CHANNEL_PARAMETER = 'offline-test'
$env:JIANGDU_STORE_PASSWORD = Read-Host '设置或输入签名密码（至少 6 位）' -MaskInput
./build.ps1
```

产物位于 `build` 目录。首次构建会创建 `local.p12`，请自行保管签名密钥和密码，不要提交到代码仓库。不同签名的应用不能直接覆盖安装。

## 离线逻辑测试

安装 Node.js 18+，将 JDK 的 bin 加入 Path。在项目根目录运行以下命令。

```powershell
node tests/handoff.test.js
javac -encoding UTF-8 -d build/test app/src/main/java/net/jiangdu/sgs/SteamFlow.java tests/SteamFlowTest.java
java -ea -cp build/test net.jiangdu.sgs.SteamFlowTest
```

APK 构建完成后，可在安装 Maven 3.9 的电脑运行 `./tests/test-ui.ps1`。脚本首次运行会下载 Robolectric 和 Android 15 测试依赖，不会连接真实账号。
