# 自动定时打开 (AutoSchedule App Start)

安卓定时自动化应用：**每天到点自动打开指定应用**（支持多任务、精确到秒、锁屏/后台触发）。

## ✨ 功能

- **多任务管理**：自由添加/删除多个「定时打开」任务，每个任务独立开关
- **精确到秒**：触发时间精确到秒（`HH:mm:ss`），测试起来秒秒钟见效
- **应用选择带搜索**：按名称或包名搜索手机里任意应用
- **锁屏/后台触发**：到点自动亮屏并呼起目标应用；锁屏时通过系统全屏通知弹出
- **悬浮窗豁免**：触发瞬间显示隐形悬浮窗，满足 Android 10+ 后台启动限制（BAL）豁免条件
- **前台保活服务**：常驻服务内自检到点触发，不依赖系统广播投递
- **开机自启**：重启后自动重建全部任务闹钟
- **厂商设置引导**：一键跳转 vivo/小米等系统的后台管理、权限页面

## 🛠 技术要点

| 机制 | 说明 |
|---|---|
| `AlarmManager.setAlarmClock` | 系统级闹钟，省电/Doze 下也能准时唤醒 |
| 悬浮窗豁免（BAL） | Android 14+ 要求后台启动 Activity 时应用有「可见悬浮窗」，触发时先挂 1x1 隐形悬浮窗满足条件 |
| 全屏通知兜底 | 锁屏时走系统全屏通知（full-screen intent）弹出，系统级豁免 |
| 前台服务自检 | 每 20 秒检查任务列表，到点直接触发，不依赖广播投递 |
| `Fast-Start` 编译 | 纯 Java + aapt2/d8/apksigner 命令行构建，无 Gradle 依赖 |

## 📦 构建

需要：**JDK 17+**、**Android SDK**（build-tools 35.0.0、platforms;android-35）。

```powershell
# 直接执行（同目录需要 tools/jdk 与 tools/sdk）
powershell -ExecutionPolicy Bypass -File build.ps1

# 调试版（adb run-as 可读写内部数据，便于调试）
powershell -ExecutionPolicy Bypass -File build.ps1 -Debug
```

产物：`build/xiaoheihe-auto.apk`（`-Debug` 时构建 debuggable 变体）。

> 签名密钥保存在 `keystore/`（**不会提交到仓库**），重复构建会沿用同一签名。

## 📲 安装

```bash
adb install -r build/xiaoheihe-auto.apk
```

## ⚠️ 国产系统（vivo/小米/OPPO/华为）注意事项

这些系统默认会**冻结后台应用并拦截广播投递**（日志可见 `fast_freezer`），导致到点不触发。
需要在系统设置里允许本应用：

1. **自启动 / 后台耗电管理**：允许「自启动」「后台高耗电」「被系统唤醒」
2. **权限管理**：允许「悬浮窗」「后台弹出界面」「通知」
3. 建议在最近任务中**锁定**本应用

应用内置三个设置跳转按钮（电池优化 / 应用权限 / 耗电管理），直达对应页面。

## 📄 License

[MIT](LICENSE)

## 🔒 隐私

本应用完全本地运行，不联网、不收集任何数据、仅在你的手机上执行定时打开动作。