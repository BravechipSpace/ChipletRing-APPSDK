# Proposal

## Why

内部需要自动化验证"戒指复位后 App 能否重新扫描并恢复连接"。目前该流程只能人工反复操作（手动复位、手动断连、手动扫描连接），效率低且无法留痕。按《demo移植文档.md》2026-12-25 修订（内部复位循环测试，0x11/0x00 + 0xF2/0x09），在 demo 中新增一个自动循环测试页，全程日志落盘，便于内部分析复位后重连的可靠性。

## What Changes

- 新增 `InternalTestActivity`（内部复位循环测试页）：开启后自动循环执行"读软件版本号（0x11/0x00）→ 间隔 200ms 发复位（0xF2/0x09）→ 戒指断连 → 扫描目标戒指 → 搜到即连 → 连接成功自动进入下一轮"，直到点击"停止"
- 扫描期间每 30s 无结果打印一条日志并继续扫描；搜到目标 MAC 立即停止扫描并发起连接；连接过程逐状态打印（CONNECT_STATE 1~11 全状态）
- 页面日志同步追加保存到应用内部存储 `LM/internal_test.txt`（页面超 500 行自动裁剪头部，文件保留完整历史）
- 新增布局 `activity_internal_test.xml`：开启/停止按钮、轮次显示、日志区（300dp 滚动）、复制/清除日志按钮
- `AndroidManifest.xml` 注册新 Activity
- `TestActivity` 新增入口按钮"内部复位循环测试(0x11/0x00+0xF2/0x09)"并注册点击跳转
- `TestActivity` handler 101 断连自动重连增加抑制判断：`InternalTestActivity.sTesting == true` 时跳过自动重连，避免测试页与主页面同时发起连接（移植必做项）
- SDK 零改动：仅使用 aar 既有方法（已用 javap 对 1.8.7 aar 验证通过）

## Capabilities

### New Capabilities

- `internal-reset-loop-test`: 内部复位循环测试能力——复位后自动扫描重连的循环流程控制（轮次推进、扫描超时汇报、断连兜底、连接状态跟踪）、测试启停与目标 MAC 获取、与主页面自动重连的互斥抑制、页面日志双写（TextView + internal_test.txt 文件）

### Modified Capabilities

（无——现有 spec 清单为空，本变更为纯新增能力）

## Impact

- **新增文件**：`app/src/main/java/com/lomo/demo/activity/InternalTestActivity.java`、`app/src/main/res/layout/activity_internal_test.xml`
- **修改文件**：`app/src/main/AndroidManifest.xml`（注册 Activity）、`app/src/main/res/layout/activity_test.xml`（入口按钮）、`app/src/main/java/com/lomo/demo/activity/TestActivity.java`（按钮注册 + onClick 分支 + handler 101 抑制）
- **SDK 依赖**：`LmAPILite.GET_VERSION(boolean, IVersionListenerLite)`、`LmAPILite.RESET_RESTART()`（继承自 BaseLmAPi）、`LmAPILite.addWLSCmdListener/removeWLSCmdListener`、`BLEUtils.connectLockByBLE/disconnectBLE/startLeScan/stopLeScan/setGetToken`、`ImageSaverUtil.saveImageToInternalStorage`、`BLEService.CONNECT_STATE_*` 常量、`IVersionListenerLite.versionResult(String, String)`——均已在 libs `ChipletRing-1.8.7-release.aar` 中验证存在，无依赖变更
- **运行时行为**：测试运行期间 TestActivity 的断连自动重连被抑制；停止/销毁后恢复正常。日志写入应用内部私有目录 `LM/internal_test.txt`
- **使用前提**：进入测试页前戒指处于已连接状态（从 SharedPreferences `"address"` 取目标 MAC，与 TestActivity 断连重连同源）
