# 配速冲刺 1000m (PaceSprint Android)

专为 **5:00 → 4:20 省考 1000 米提速训练** 打造的原生安卓 App（Kotlin + Jetpack Compose + Material 3），完整集成 **原生 GPS 测距配速**、**AI 云端计划同步** 和 **GitHub Releases 远程更新**。

## 核心能力

1. **三阶段 5:00 → 4:20 训练计划**：内置打底期、提速期、巩固期及三大防伤要点。
2. **原生 GPS 测距配速 + 语音教练 + 步频节拍器**：不依赖谷歌框架，兼容所有国内安卓手机；支持每公里语音播报、第一组防超速预警、176–184 BPM 步频节拍器及可选 GPS 自动计圈。
3. **AI 远程计划同步（免重装）**：已预绑定 Google Drive 中的 `PaceSprint_Plan.json`，启动自动拉取，也支持右上角一键刷新、粘贴 Markdown 表格/JSON 或导入本地文件。
4. **App 远程版本更新（GitHub Releases）**：启动自动检查新版本并弹窗下载覆盖安装，保留全部本地跑步打卡记录。

## 一键发版与远程更新配置

1. 在 GitHub 建仓库（例如 `maybejasi/pacesprint-android`），把本目录内容推到 `main` 分支。
2. **（推荐，保证覆盖安装不丢数据）** 在本机生成一次固定签名密钥：
   ```bash
   keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias pacesprint
   base64 -w 0 release.jks
   ```
   在 GitHub 仓库的 **Settings → Secrets and variables → Actions** 中添加 4 个 Secret：
   - `ANDROID_KEYSTORE_BASE64`（上一步输出的 base64 字符串）
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`（如 `pacesprint`）
   - `KEY_PASSWORD`
3. 以后每次改完功能想远程推送新版给手机，只需打一个版本 Tag 并推送：
   ```bash
   git tag v1.0.1
   git push origin v1.0.1
   ```
   GitHub Actions 会自动编译签名 APK 并发布 Release，手机打开 App 就会自动弹窗提示更新。
