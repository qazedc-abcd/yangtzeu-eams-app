# 长大教务 · YangtzeU EAMS

<p align="center">
  <strong>专为长江大学教务系统（深信服 aTrust + 树维 EAMS）打造的轻量、离线优先原生 Android 客户端</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Target%20SDK-36%20(Android%2016)-4285F4" alt="Target SDK 36" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.2.20" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-00897B" alt="Jetpack Compose Material 3" />
  <img src="https://img.shields.io/badge/Version-0.9.2-orange" alt="Version 0.9.2" />
  <img src="https://img.shields.io/badge/License-MITNC--1.0-red.svg" alt="License: MITNC-1.0" />
</p>

---

## 项目简介

**长大教务（YangtzeU EAMS）** 采用 **Kotlin + Jetpack Compose** 原生开发，结合 **Material 3（支持 Android 12+ 动态取色）** 与简洁圆角卡片设计，针对长江大学校园网 / 深信服 aTrust 与老版树维教务系统做了深度适配。

- **应用包名**：`com.zccc.yu.jwc`
- **当前版本**：`0.9.2`（`versionCode = 31`）
- **系统支持**：Android 8.0（API 26）及以上，针对 Android 16（API 36）适配实时动态通知
- **GitHub 仓库**：[qazedc-abcd/yangtzeu-eams-app](https://github.com/qazedc-abcd/yangtzeu-eams-app)
- **安装包下载**：[v0.9.2 直链下载](https://upd.yujwc.zichenccc.cn/apk/yangtzeu-eams-v0.9.2-release.apk) ｜ [GitHub Releases](https://github.com/qazedc-abcd/yangtzeu-eams-app/releases/tag/v0.9.2) ｜ [中国移动云盘分享页](https://yun.139.com/shareweb/#/w/i/2zwSfp4Eb22ug)
- **项目介绍页**：[https://yujwc.zichenccc.cn/](https://yujwc.zichenccc.cn/)（[GitHub Pages](https://qazedc-abcd.github.io/yangtzeu-eams-app/)）

---

## 核心特性

### 1. aTrust 单点免密登录（完整保留安全校验）
- **原样走学校统一身份认证**：支持账号密码、图形验证码、微信扫码及 aTrust 短信二次验证，不跳过、不绕过任何官方安全校验。
- **单点直达教务系统**：通过统一认证门户后自动走 `/eams/localLogin.action` 单点通道直达教务首页，无需重复输入教务独立密码。
- **原生备用登录卡片**：若单点跳转偶发落回老版教务独立登录页，自动以原生 Material 3 表单接管（支持同源图形验证码显示与刷新），并可选通过 **Android Keystore（AES-GCM）** 加密记住教务密码。

### 2. 离线优先，夜间停服也能查课表
- **离线优先与新鲜度提示**：打开 App 秒开本地离线缓存，课表页常驻显示上次同步时间（缓存超过 14 天自动提醒）；解析异常时不会覆盖已有的有效离线缓存，避免误清空课表。
- **夜间友好与跨日刷新**：即使在 23:00 后教务服务器关闭或处于无网环境，课表、成绩、考试安排仍可随时离线查看；跨日回到前台时自动刷新“今日”高亮与当前教学周，并在日期超出本学期周次范围时提示校准。

### 3. 紧凑贴边 5 大节课表、自由调课与自建日程
- **紧凑顶栏与 5 大节作息**：贴合状态栏的紧凑顶栏设计，最大化课表网格纵向显示空间；内置长江大学默认 5 大节作息（`08:00 - 20:35`：第 1 大节 `08:00 - 09:35`、第 2 大节 `10:05 - 11:40`、第 3 大节 `14:00 - 15:35`、第 4 大节 `16:05 - 17:40`、第 5 大节 `19:00 - 20:35`）并支持全部自定义修改。
- **精准教学周管理**：通过日历选择器指定本学期第一周（自动对齐至周一），精确显示每日公历日期与当前教学周；支持左右滑屏切周、一键回本周、课程列表与详情弹窗，总周数随课程与调课范围动态扩展至最高 30 周。
- **全自由度调课与周次编辑**：支持长按课程卡片拖拽调课或点击编辑，可选「**仅换该周这一节**」「**从该周起后续原定周**」或「**自定义周次范围**」（支持自由增减任意教学周，例如将 12–18 周延长至 12–19 周、单双周切换或按自定义周次批量停课），同时支持跨周调课、修改教室/名称/教师备注、目标时段冲突检测与两课一键互换，并可随时恢复原课。
- **任意时段添加自定义课程与日程**：点击课表任意空白格或顶栏 `+` 按钮即可创建自定义课程/事项（默认选中当前周，支持一次多选星期、自定义起止周与周次面板点选），创建后支持随时二次编辑全部属性、拖拽临时调课或删除。
- **每项课程/事项均支持自定义具体时间**：无需受限于固定课表大节时间，可随时切换为自定义时间模式，通过安卓原生圆盘时间选择器（并支持切换数字输入）设定任意起止时间（`HH:mm - HH:mm`）；自定义时间卡片按时间轴比例定位并直接展示具体时段，课前动态通知与晚自习冲突判断全链路按实际时间同步生效。
- **非破坏性本地叠加存储**：调课规则与自建课程均按学期独立保存，重新同步官方教务缓存不会丢失本地编辑，切换账号时自动隔离清理。

### 4. 早晚自习智能排期
- **灵活开关与自定义**：早自习默认 `07:20 - 07:55`（周一至周五），晚自习默认 `19:00 - 21:00`（周日、周一至周四），时间、生效星期与教室均可自定义。
- **智能教室规则**：
  - **早自习**：默认开启「**早八有课时自动沿用早八教室**」，其余早八无课日走默认教室，也支持按星期单独覆盖。
  - **晚自习**：支持统一默认教室与按星期单独覆盖；**当晚间存在与晚自习时段冲突的正式课程、调课课程或自定义时间课程/日程时，自动隐藏晚自习，以实际课程安排为准**。

### 5. 法定节假日与调休调课
- **年度节假日库在线同步**：接入开源中国法定节假日数据库（`NateScarlet/holiday-cn`，多节点 CDN 自动回退），按年离线缓存。
- **自动放假与调休换课**：
  - 法定放假日自动在表头标注（如 `国庆·休`），开启「法定节假日自动放假」后自动隐藏当天课程与自习，通知保持安静。
  - 自动列出法定调休补班日（如 `国庆·班`），支持指定按某具体日期或某星期几的课表上课，并可手动添加校运会停课等临时安排。
  - 放假与调课规则对**课表网格、早晚自习与状态栏动态通知**全链路同步生效。

### 6. 上课与考试实时动态通知（类灵动岛）
- **实用提醒时机与精准调度**：课前 **20 分钟**、考前 **60 分钟** 按下一节课程/考试时间点精准触发提醒（考试优先级高于课程与自习，且与界面所选考试批次保持同步）；支持「**上课后自动隐藏**」开关，并在设备重启、应用更新或系统时间变更后自动恢复调度。
- **胶囊优先显示地点**：赶往教学楼或考场时抬头即见教室与座位信息。
- **多系统适配与平滑回落**：
  - **Android 16（API 36）**：采用官方 **Live Updates**（`POST_PROMOTED_NOTIFICATIONS` + `Notification.ProgressStyle` + `setShortCriticalText`），在 ColorOS 16 / 澎湃 OS 3 / OriginOS 6 等系统上原生映射为状态栏实时胶囊。
  - **重要权限提醒**：需在系统设置中手动为「长大教务」开启 **“实时更新”** 类权限（各系统常见叫法：**流体云 / 原子胶囊 / 原子岛 / 焦点通知 / 实时更新**），否则仅显示普通通知而不会在顶部状态栏弹出实时胶囊；可在 App 内 **「设置 → 上课与考试动态通知 → 去系统设置开启“实时更新”胶囊权限」** 一键跳转。
  - **Android 15 及以下 / 未白名单机型**：附带标准焦点通知扩展参数，并自动平滑回落为 Android 原生实时进度常驻通知。

### 7. 成绩、考试、学籍与内置网页版教务
- **全页面一键全量 6 步同步**：课表、成绩、考试、我的等页面顶部统一刷新入口，一键按安全间隔同步全部 6 项教务数据（含全部历史成绩），实时展示全局进度条，并在遇会话过期时自动短路中断。
- **成绩查询**：支持按学期查看与全部历史成绩（含必修汇总与学分加权绩点），点击卡片展开完整明细。
- **考试安排**：自动读取考试批次，突出展示考试时间、考场地点与座位号。
- **原生量化评教**：原生适配树维 EAMS 量化评教，支持按学期查看评教进度与筛选待评课程、多教师分别评教、问卷一键快捷填充（仍可逐题微调）、实时总分计算、必答/冲突校验与二次确认提交。
- **学籍与培养计划**：展示学籍详情与计划完成概览。
- **内置完整网页版教务（掉线无缝重登）**：共享同一套登录态，可直接办理选课、培养方案、站内消息等其他网页端功能；通过请求头代理剥离 Android WebView 默认附带的 `X-Requested-With` 头解决白屏与菜单缺失问题，并自动拦截登录态失效跳转引导重登，登录完成后自动回到网页版教务。

### 8. 云端检查更新与远程公告
- **主备双节点检查更新**：优先请求 `upd.yujwc.zichenccc.cn`，失败时自动回退至 GitHub Pages（`yujwc.zichenccc.cn/update.json`），同时支持云端公告展示与已读状态记录。
- **SHA-256 校验与应用内安装**：应用内下载新版 APK 时展示下载进度，下载完成后强制校验 `SHA-256` 摘要，校验通过后通过 `FileProvider` 一键调起系统安装器。

---

## 隐私与安全

- **零第三方后端**：除用户主动同步开源法定节假日 JSON（`NateScarlet/holiday-cn`）及只读检查应用版本更新（`upd.yujwc.zichenccc.cn` / `yujwc.zichenccc.cn/update.json` / GitHub Releases，使用独立无 Cookie 客户端）外，App 仅与长江大学官方域名直接通信，不经过任何第三方中转或统计服务器。
- **本地加密与账号隔离**：aTrust / 统一身份认证密码从不保存；教务备用密码仅在用户主动开启「记住教务密码」时，使用 **Android Keystore（AES-GCM）** 加密存储于本机私有目录。切换不同学号登录时自动清理上一账号的离线缓存与状态，并通过备份规则禁止系统云备份/设备迁移导出应用私有数据。
- **脱敏诊断日志与严格 WebView 边界**：导出日志自动剥离 URL 中的 `ticket`、`token`、`jsessionid` 等敏感参数，且不包含学籍、联系方式等个人缓存正文；WebView 禁止混合内容并仅放行学校官方受控域名的弹窗跳转。

---

## 项目结构

```text
yangtzeu-eams-app/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   └── java/com/zichen/yueams/
│       │       ├── App.kt                     # 应用入口与核心依赖初始化
│       │       ├── data/                      # 数据模型、本地缓存、节假日与作息配置
│       │       ├── net/                       # OkHttp / WebView Cookie 同步与教务请求
│       │       ├── notify/                    # 课前/考前实时动态通知（Live Updates）
│       │       ├── parse/                     # 树维 EAMS HTML/JSON 解析器
│       │       ├── ui/                        # Jetpack Compose 页面与 Material 3 主题
│       │       └── update/                    # 云端检查更新、SHA-256 校验与 APK 安装
│       └── test/                              # 单元测试（课表配置、节假日调度、解析、更新与通知）
├── docs/
│   ├── index.html                             # 项目开源介绍页（含实机展示，可用于 GitHub Pages）
│   ├── download.html                          # 下载中转页（自动跳转至中国移动云盘分享页）
│   ├── update.json                            # 云端版本更新与公告清单（GitHub Pages 备用源）
│   └── images/                                # 实机展示截图资源
├── build.gradle.kts
├── settings.gradle.kts
└── .gitignore
```

---

## 技术栈

| 类别 | 组件 / 版本 |
| :--- | :--- |
| 开发语言 | Kotlin `2.2.20` |
| UI 框架 | Jetpack Compose（BOM `2025.08.00`）+ Material 3 |
| 网络请求 | OkHttp `4.12.0` |
| HTML 解析 | Jsoup `1.21.1` |
| 异步协程 | `kotlinx-coroutines-android` `1.10.2` |
| 构建工具 | Android Gradle Plugin `8.13.1` / Gradle `8.14` / JDK 17 |

---

## 本地构建与签名

### 环境要求
- **JDK 17**
- **Android SDK**：`compileSdk = 36`，`minSdk = 26`，`targetSdk = 36`
- **Gradle**：内置 Gradle Wrapper，无需额外安装

### 常用命令

```powershell
# 运行单元测试
.\gradlew.bat testDebugUnitTest

# 打包 Debug APK
.\gradlew.bat assembleDebug

# 打包 Release APK（开启 R8 代码压缩与资源优化）
.\gradlew.bat assembleRelease
```

### 正式签名配置（V1 + V2 + V3）

如需使用正式密钥签名，请在项目根目录新建 `keystore.properties`（已在 `.gitignore` 中忽略，**切勿提交到仓库**）：

```properties
storeFile=release-signing/yu-jwc-release.jks
storePassword=你的密钥库密码
keyAlias=yu_jwc_release
keyPassword=你的密钥密码
```

未配置 `keystore.properties` 时，`assembleRelease` 会自动回落为本机 `debug` 签名，方便本地开发与二次构建。

---

## 贡献指南

欢迎通过 Issue 或 Pull Request 参与改进：

1. Fork 本仓库并创建特性分支（如 `feat/xxx` 或 `fix/xxx`）。
2. 提交修改前请运行 `.\gradlew.bat testDebugUnitTest` 确保单元测试通过。
3. 切勿提交 `keystore.properties`、`release-signing/`、`local.properties` 或任何个人学籍/课表抓包数据。

---

## 免责声明

本项目为非官方第三方开源客户端，与长江大学及上海树维公司无任何隶属关系，仅供本校学生个人学习与日常查询课表使用。请严格遵守学校网络与信息安全相关规定，切勿高频刷接口或用于任何违规用途。

---

## 开源协议

本项目使用MITNC-1.0协议。
