# Design

## Context

当前在 **main** 分支，SDK aar 为 `ChipletRing-1.8.7-release.aar`。《demo移植文档.md》"三、内部复位循环测试页"章节已给出完整实现方案（InternalTestActivity 全文、布局全文、修改点），实现按文档代码全文落地。

勘察确认的现状：

- `TestActivity.java` L125 handler 101：断连后延迟重连，MAC 取自 `UtilSharedPreference.getStringValue(this, "address")`，条件 `!TextUtils.isEmpty(mac) && !BLEUtils.isGetToken() && App.needAutoConnect`
- `com.lomo.demo.base.BaseActivity` 已存在，新页面直接继承
- 文档 3.3.b/c 提到的"压力冻结延时按钮（bt_stress_freeze_delay）"在 main 分支 TestActivity 中**不存在**（该描述面向外部移植方），入口按钮需按 main demo 实际布局放置
- SDK 签名已用 javap 对 1.8.7 aar 验证：`GET_VERSION(boolean, IVersionListenerLite)`、`BaseLmAPi.RESET_RESTART()`（`LmAPILite extends BaseLmAPi`）、`addWLSCmdListener/removeWLSCmdListener`、`BLEUtils.connectLockByBLE/disconnectBLE/startLeScan/stopLeScan/setGetToken`、`ImageSaverUtil.saveImageToInternalStorage`、`BLEService.CONNECT_STATE_*` 全部常量、`IVersionListenerLite.versionResult(String, String)` 均存在

## Goals / Non-Goals

**Goals:**

- 按文档全文新增测试页，行为与文档 3.1 功能说明一致（轮次流程、30s 汇报、15s 兜底、逐状态日志、日志双写）
- 与 main demo 现有代码结构（BaseActivity、handler 101、按钮注册模式）无缝衔接

**Non-Goals:**

- 不改动 SDK（blelibrary）任何代码
- 不做复位成功率的统计报表/导出功能（仅日志落盘）
- 不改主页面连接流程本身

## Decisions

1. **实现照抄文档全文，不自行重构**
   文档是移植权威依据（项目硬约束：Demo 适配必须严格遵循移植文档），其代码已考虑兜底、防卡死、内存裁剪等细节。偏差仅限下述第 2 条。

2. **入口按钮位置按 main 实际布局调整**
   文档说"压力冻结延时按钮之后"，但 main 分支无该按钮。决策：`bt_internal_reset_test` 按钮放在 activity_test.xml 按钮区合适的现有行之后（具体落点在 tasks 中按实际布局行号确定），注册与 onClick 分支跟随现有代码模式（`findViewById(...).setOnClickListener(this)` + `if(view.getId()==...)` 分支）。
   替代方案：强插到文档指定位置——不可行，引用的锚点不存在。

3. **互斥用 `public static volatile boolean sTesting`**
   同包静态标志是最小改动方案：TestActivity handler 101 分支开头加 `if (InternalTestActivity.sTesting) { handler.removeMessages(101); return false; }`，无需传参或事件总线。volatile 保证跨线程可见。开启时置 true，停止/`onDestroy` 置 false。
   替代方案：广播/回调通知主页面——改动面大，收益为零。

4. **目标 MAC 取自 SharedPreferences `"address"`**
   与 TestActivity handler 101 断连重连同源，保证目标一致。不使用 `BluetoothState.deviceAddress`：文档指出 `setConnectionState` 全工程无调用点，该字段恒为初始值，不可用。

5. **日志双写走统一入口 `addLog`**
   UI 显示（runOnUiThread + 500 行裁剪 + 自动滚动到底）与文件写入（`ImageSaverUtil.saveImageToInternalStorage(..., "LM", "internal_test.txt", true)` 追加模式）在同一方法内完成，避免遗漏。文件写入为同步落盘——遵循项目经验：异步写会在进程被杀时丢日志。

6. **页面继承 BaseActivity**
   main 分支 BaseActivity 已含通用生命周期处理，与文档"项目无 BaseActivity 则改 extends AppCompatActivity"的前提相符（本项目有）。

## Risks / Trade-offs

- [测试页与主页面同时发起连接导致连接冲突] → sTesting 抑制 handler 101（文档标注"移植必做"），tasks 中单列任务并验证
- [复位未生效（无断连回调）导致流程卡死] → 15s 兜底定时器强制进入扫描
- [长时间循环页面内存增长] → 超 500 行移除头部；文件侧保留完整历史供事后分析
- [项目 SDK 版本过旧缺方法导致编译失败] → 已 javap 验证 1.8.7 aar 全部签名存在；tasks 含编译验证步骤
- [LeScanCallback 为已废弃 API] → SDK 既有扫描入口即此 API，与 SDK 惯例保持一致，不在 demo 层替换

## Migration Plan

纯 demo 新增，无数据/协议迁移。回滚方式：删除 `InternalTestActivity.java`、`activity_internal_test.xml`，撤销 Manifest 注册、activity_test.xml 按钮、TestActivity 三处修改即可。

## Open Questions

无——文档方案完整，勘察发现的偏差（入口按钮锚点）已按实际布局决策。
