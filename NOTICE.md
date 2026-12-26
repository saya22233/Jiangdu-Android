# 项目来源与致谢

江渡是独立维护的 Android 适配项目。感谢下列作者公开了网页登录器源码。江渡与上游项目、游卡和 Valve 均无隶属关系。

## 原始登录器

**[@Clarrycy（暗鹊）](https://github.com/Clarrycy)** 是 [锦囊妙计](https://github.com/Clarrycy/jinnangmiaoji) 中《统一登录器》的第一作者。[原始脚本固定版本](https://github.com/Clarrycy/jinnangmiaoji/blob/83e905b11f1752015c3e15a42157ebc9d8bbad91/jinnangdai/payload/unified-login.user.js) 对应上游记录的来源。该部分沿用 [Apache License 2.0](app/src/main/assets/LICENSE-Apache-2.0.txt)。

## 直接使用的上游版本

**[@softbad123](https://github.com/softbad123)** 在原作基础上维护、整理并扩展了 [三国杀一将成名 · 多渠道网页登录器](https://github.com/softbad123/sanguosha-channel-login)。江渡采用其中 [v1.5.0](https://github.com/softbad123/sanguosha-channel-login/tree/v1.5.0) 的 Steam 网页授权与游戏交接逻辑。可查阅固定版本的 [登录引擎](https://github.com/softbad123/sanguosha-channel-login/blob/c98242c897e629ed524b8447f5f4312e9f3d90ad/_direct_engine.js)、[第三方代码说明](https://github.com/softbad123/sanguosha-channel-login/blob/c98242c897e629ed524b8447f5f4312e9f3d90ad/THIRD_PARTY_NOTICES.md) 和 [贡献者说明](https://github.com/softbad123/sanguosha-channel-login/blob/c98242c897e629ed524b8447f5f4312e9f3d90ad/CONTRIBUTORS.md)。

上游维护者新增部分适用 [MIT License](app/src/main/assets/LICENSE-MIT.txt)。Copyright (c) 2026 softbad123。

仓库随附 [上游 v1.5.0 的第三方代码声明原文](docs/upstream/THIRD_PARTY_NOTICES.md) 和 [Apache 2.0 许可证副本](docs/upstream/LICENSES/Apache-2.0.txt)。声明覆盖上游的多个渠道，江渡只使用其中的 Steam 登录流程。

## Android 端的改动

本仓库由 [@saya22233](https://github.com/saya22233) 发布。只保留 Steam 渠道，使用安卓原生界面、系统 WebView 和 HTTPS 请求处理授权与登录。网页交接脚本针对安卓消息接口、分阶段加载和异常返回做了修改。安卓端另行实现账号隔离、网络状态监听、断线重试和横屏显示。

v1.2.0 安装包沿用上游登录器的渠道签名参数。公开源码将此参数改为构建时提供，示例配置只用于离线测试。

| 本仓库文件 | 作用 |
| --- | --- |
| [SteamFlow.java](app/src/main/java/net/jiangdu/sgs/SteamFlow.java) | 改写 Steam 授权流程及一次性返回校验 |
| [Exchange.java](app/src/main/java/net/jiangdu/sgs/Exchange.java) | 改写游卡请求与返回值校验 |
| [handoff.js](app/src/main/assets/handoff.js) | 改写上游引擎中的网页加载判断和游戏交接逻辑 |
| [MainActivity.java](app/src/main/java/net/jiangdu/sgs/MainActivity.java) | 集成原生界面、WebView、账号管理与断线恢复 |

## 其他依赖

应用使用 AndroidX WebKit 1.10.0，由 Android Open Source Project 提供，适用 [Apache License 2.0](app/src/main/assets/LICENSE-Apache-2.0.txt)。安装包内附 [出处说明](app/src/main/assets/NOTICE.txt) 和上述许可全文。上游许可证仅说明对应代码的授权范围。
