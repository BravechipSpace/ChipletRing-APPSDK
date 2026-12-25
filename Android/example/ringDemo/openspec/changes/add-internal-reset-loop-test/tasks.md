# Tasks

## 1. 新增文件（照抄文档全文）

- [x] 1.1 新建 `app/src/main/java/com/lomo/demo/activity/InternalTestActivity.java`，内容按《demo移植文档.md》3.2 节全文（含 `sTesting` 静态标志、轮次流程、30s 扫描汇报、15s 断连兜底、500 行裁剪、`LM/internal_test.txt` 双写、`connectStateText` 全状态映射）；验证：文件创建后确认 `LmAPILite.GET_VERSION` / `RESET_RESTART` / `ImageSaverUtil.saveImageToInternalStorage` / `BLEService.CONNECT_STATE_*` 引用与文档一致
- [x] 1.2 新建 `app/src/main/res/layout/activity_internal_test.xml`，内容按文档 3.2 节全文（开启/停止、轮次、300dp 日志 ScrollView、复制/清除）；验证：`python -c "from xml.dom import minidom; minidom.parse(...)"` 校验通过

## 2. 接入修改（main demo 实际结构）

- [x] 2.1 `AndroidManifest.xml` 在 TestActivity 注册之后按文档 3.3.a 追加 InternalTestActivity 声明；验证：Manifest 解析正常、activity 名称与新增类全限定名一致
- [x] 2.2 `activity_test.xml` 按钮区新增 `bt_internal_reset_test` 入口按钮（文档 3.3.b 样式；main 分支无"压力冻结延时"锚点按钮，落点放在现有按钮区合适行之后）；验证：XML minidom 校验通过，ScrollView 直接子节点约束未被破坏
- [x] 2.3 `TestActivity.java` 新增按钮注册 `findViewById(R.id.bt_internal_reset_test).setOnClickListener(this);`（监听注册区）与 onClick 跳转分支（末尾 `bt_device_key_auth` 分支之后，`Intent` 跳 InternalTestActivity）；验证：两处代码与现有按钮模式一致
- [x] 2.4 `TestActivity.java` handler 101 分支开头加互斥抑制（文档 3.3.d，移植必做）：`if (InternalTestActivity.sTesting) { handler.removeMessages(101); return false; }`；验证：抑制代码位于原重连逻辑之前，同包无需 import

## 3. 编译与集成验证

- [x] 3.1 运行 `.\gradlew.bat :app:compileDebugJavaWithJavac --console=plain --no-daemon`，确认 BUILD SUCCESSFUL；验证：无编译错误
- [x] 3.2 对照 spec 场景做静态核对：开启前置检查（未连接提示）、单轮流程日志顺序（读版本→复位→断连→扫描→连接）、30s/15s/2s 定时逻辑、停止汇总、onDestroy 清理；验证：逐条核对 spec 中 8 个 Requirement 对应代码路径

## Workflow follow-up

- 真机冒烟：连接戒指 → 开启测试 → 观察至少 2 轮完整循环 → 停止 → 确认 `LM/internal_test.txt` 已生成且含时间戳日志
- 新文件提交时注意 `.gitignore` 拦截问题：`git add -f` 强制加入索引（历史教训：IDE 提交看不到 untracked 新文件导致漏提交）
- 归档前按项目 review 要求走 openspec archive 流程
