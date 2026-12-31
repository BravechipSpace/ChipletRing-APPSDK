package com.lomo.demo.activity;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.text.method.ScrollingMovementMethod;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

import com.lm.sdk.BLEService;
import com.lm.sdk.LmAPILite;
import com.lm.sdk.lmApiInter.IResponseListenerLite;
import com.lm.sdk.lmApiInter.IVersionListenerLite;
import com.lm.sdk.utils.BLEUtils;
import com.lm.sdk.utils.ImageSaverUtil;
import com.lm.sdk.utils.UtilSharedPreference;
import com.lomo.demo.R;
import com.lomo.demo.base.BaseActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 内部复位循环测试页（0x11/0x00 读软件版本号 + 0xF2/0x09 复位测试）
 * 循环流程：读版本号 -> 间隔200ms发复位 -> 戒指断连 -> 扫描（30s无结果打一条日志）-> 搜到即连
 * -> 连接成功后自动进入下一轮，直到点击停止。全部日志同步保存 LM/internal_test.txt
 * 使用前提：进入本页前戒指处于已连接状态（SDK 已记录目标 MAC）
 */
@SuppressLint("MissingPermission")
public class InternalTestActivity extends BaseActivity implements IResponseListenerLite, View.OnClickListener {

    private TextView tvLog;
    private TextView tvRound;
    private ScrollView svLog;

    private static final int SCAN_REPORT_PERIOD_MS = 30 * 1000;   // 扫描30s无结果汇报一次
    private static final int RESET_SEND_DELAY_MS = 200;           // 版本号指令后200ms发复位
    private static final int RESET_ACK_FALLBACK_MS = 15 * 1000;   // 复位后15s未收到断连的兜底
    private static final int SCAN_START_DELAY_MS = 1 * 1000;      // 断连后延迟1s再扫描（避开SDK断连清理窗口）
    private static final int NEXT_ROUND_DELAY_MS = 2 * 1000;      // 连接成功后延迟2s开始下一轮
    private static final int RECONNECT_RETRY_DELAY_MS = 5 * 1000; // 重连阶段断开后间隔5s重新扫描（防止连接尝试失败后流程卡死）

    /**
     * 测试进行中标志：TestActivity 的断连自动重连（handler 101）据此跳过，避免与测试页扫描重连撞车
     */
    public static volatile boolean sTesting = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault());

    private volatile boolean running = false;      // 测试循环开关
    private boolean waitingDisconnect = false;     // 已发复位，等待戒指断连
    private int round = 0;
    private String targetMac = "";
    private int logLineCount = 0;

    private final IVersionListenerLite versionListener = new IVersionListenerLite() {
        @Override
        public void versionResult(String softwareVersion, String hardwareVersion) {
            addLog("收到软件版本号: " + softwareVersion);
        }
    };

    private final BluetoothAdapter.LeScanCallback leScanCallback = new BluetoothAdapter.LeScanCallback() {
        @Override
        public void onLeScan(BluetoothDevice device, int rssi, byte[] scanRecord) {
            if (!running || TextUtils.isEmpty(targetMac) || device == null) {
                return;
            }
            if (device.getAddress() != null && device.getAddress().equalsIgnoreCase(targetMac)) {
                addLog("搜到目标戒指 MAC=" + device.getAddress() + " RSSI=" + rssi + "，停止扫描并发起连接");
                stopScanAndTimer();
                BLEUtils.connectLockByBLE(InternalTestActivity.this, device);
            }
        }
    };

    private final Runnable scanReportRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            addLog("30s未扫描到目标戒指(" + targetMac + ")，继续扫描");
            mainHandler.postDelayed(this, SCAN_REPORT_PERIOD_MS);
        }
    };

    /** 重连阶段断开后的重试入口：间隔几秒重新扫描（mainHandler统一调度，stopTest/onDestroy一并移除） */
    private final Runnable reconnectScanRunnable = new Runnable() {
        @Override
        public void run() {
            if (running) {
                startScan();
            }
        }
    };

    private final Runnable resetAckFallbackRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running || !waitingDisconnect) {
                return;
            }
            addLog("复位后15s未收到断连回调（复位可能未生效），兜底进入扫描");
            waitingDisconnect = false;
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (running) {
                        startScan();
                    }
                }
            }, SCAN_START_DELAY_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_internal_test);
        tvLog = findViewById(R.id.tv_test_log);
        tvRound = findViewById(R.id.tv_test_round);
        svLog = findViewById(R.id.sv_log);
        findViewById(R.id.bt_start_reset_test).setOnClickListener(this);
        findViewById(R.id.bt_stop_reset_test).setOnClickListener(this);
        findViewById(R.id.bt_copy_test_log).setOnClickListener(this);
        findViewById(R.id.bt_clear_test_log).setOnClickListener(this);
        tvLog.setMovementMethod(ScrollingMovementMethod.getInstance());
        addLog("内部复位循环测试页（0x11/0x00 读版本号 + 0xF2/0x09 复位）");
        LmAPILite.addWLSCmdListener(this, this);
    }

    @Override
    public void onClick(View view) {
        if (view.getId() == R.id.bt_start_reset_test) {
            startTest();
        }
        if (view.getId() == R.id.bt_stop_reset_test) {
            stopTest();
        }
        if (view.getId() == R.id.bt_copy_test_log) {
            copyTestLog();
        }
        if (view.getId() == R.id.bt_clear_test_log) {
            clearTestLog();
        }
    }

    /**
     * 复制页面测试日志到系统粘贴板
     */
    private void copyTestLog() {
        String log = tvLog.getText().toString();
        if (log.trim().isEmpty()) {
            addLog("日志为空，无可复制内容");
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("internal_test_log", log));
        addLog("测试日志已复制到粘贴板（共 " + log.split("\n").length + " 行）");
    }

    /**
     * 清除页面测试日志（internal_test.txt 文件保留完整历史，清除标记写入文件作为分界）
     */
    private void clearTestLog() {
        tvLog.setText("");
        logLineCount = 0;
        addLog("---------- 页面日志已清除（internal_test.txt 保留完整历史）----------");
    }

    /**
     * 开启测试：前置检查（必须已连接，取demo连接时保存的目标MAC），然后开始第一轮
     */
    private void startTest() {
        if (running) {
            addLog("测试已在进行中，忽略本次开启");
            return;
        }
        // MAC来源与TestActivity断连重连同源：SharedPreferences "address"（MainActivity连接时保存）
        // 注意：BluetoothState.deviceAddress 不可用（setConnectionState 全工程无调用点，恒为初始值）
        targetMac = UtilSharedPreference.getStringValue(this, "address");
        if (TextUtils.isEmpty(targetMac) || "00:00:00:00:00:00".equals(targetMac)) {
            addLog("开启失败：当前未连接戒指（无法获取目标MAC），请先在主页面连接戒指");
            return;
        }
        running = true;
        sTesting = true;
        round = 1;
        addLog("========== 开启测试，目标戒指 MAC=" + targetMac + " ==========");
        doRound();
    }

    /**
     * 单轮流程：读版本号 -> 200ms后发复位 -> 等待断连 -> 扫描 -> 重连
     */
    private void doRound() {
        if (!running) {
            return;
        }
        tvRound.setText("轮次：第 " + round + " 轮");
        addLog("---------- 第 " + round + " 轮开始 ----------");
        // 1. 读软件版本号（0x11/0x00，SDK已有方法）
        addLog("===原始数据=== 00 [ID] 11 00 (0x11/0x00 读取软件版本号)");
        LmAPILite.GET_VERSION(true, versionListener);
        // 2. 间隔200ms发送复位测试（0xF2/0x09，SDK已有方法，发送后戒指会断连）
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!running) {
                    return;
                }
                addLog("===原始数据=== 00 [ID] F2 09 (0xF2/0x09 复位测试)");
                LmAPILite.RESET_RESTART();
                waitingDisconnect = true;
                // 兜底：15s未收到断连回调也进入扫描，防止流程卡死
                mainHandler.postDelayed(resetAckFallbackRunnable, RESET_ACK_FALLBACK_MS);
            }
        }, RESET_SEND_DELAY_MS);
    }

    /**
     * 开始扫描目标戒指（断连后调用），30s周期汇报未扫描到
     */
    private void startScan() {
        if (!running) {
            return;
        }
        stopScanAndTimer(); // 先停旧扫描实例，防止兜底与重连重试路径叠加产生重复扫描
        addLog("开始扫描目标戒指 MAC=" + targetMac);
        BLEUtils.startLeScan(this, leScanCallback);
        mainHandler.postDelayed(scanReportRunnable, SCAN_REPORT_PERIOD_MS);
    }

    private void stopScanAndTimer() {
        BLEUtils.stopLeScan(this, leScanCallback);
        mainHandler.removeCallbacks(scanReportRunnable);
    }

    /**
     * 停止测试：停止扫描、断开连接、结束循环
     */
    private void stopTest() {
        if (!running && !waitingDisconnect) {
            addLog("测试未在运行");
            return;
        }
        running = false;
        sTesting = false;
        waitingDisconnect = false;
        mainHandler.removeCallbacksAndMessages(null);
        stopScanAndTimer();
        BLEUtils.disconnectBLE(this);
        addLog("========== 测试已停止（共完成 " + (round - 1) + " 轮）==========");
        tvRound.setText("轮次：已停止（共 " + (round - 1) + " 轮）");
    }

    /**
     * 统一日志入口：页面显示 + 本地文件双写
     */
    private void addLog(String value) {
        final String line = timeFormat.format(new Date()) + "  " + value + "\n";
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                tvLog.append(line);
                // 防止长时间循环测试内存增长：超过500行移除头部
                logLineCount++;
                if (logLineCount > 500) {
                    CharSequence text = tvLog.getText();
                    int idx = text.toString().indexOf('\n');
                    if (idx >= 0) {
                        tvLog.setText(text.subSequence(idx + 1, text.length()));
                        logLineCount--;
                    }
                }
                svLog.post(new Runnable() {
                    @Override
                    public void run() {
                        svLog.fullScroll(View.FOCUS_DOWN);
                    }
                });
            }
        });
        ImageSaverUtil.saveImageToInternalStorage(getApplication(), line, "LM", "internal_test.txt", true);
    }

    // ==================== 连接状态回调（IResponseListenerLite）====================

    @Override
    public void lmBleConnecting(int code) {
        addLog("连接状态(" + code + "): " + connectStateText(code));
    }

    @Override
    public void lmBleConnectionSucceeded(int code) {
        addLog("连接状态(" + code + "): " + connectStateText(code));
        if (running && code == BLEService.CONNECT_STATE_SUCCESS) {
            BLEUtils.setGetToken(true); // 与demo惯例一致：连接成功后置token，保证下一轮指令可发送
            waitingDisconnect = false;
            mainHandler.removeCallbacks(resetAckFallbackRunnable);
            addLog("第 " + round + " 轮完成：复位→断连→扫描→重连成功");
            round++;
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (running) {
                        doRound();
                    }
                }
            }, NEXT_ROUND_DELAY_MS);
        }
    }

    @Override
    public void lmBleConnectionFailed(int code) {
        addLog("连接状态(" + code + "): " + connectStateText(code));
        if (running && code == BLEService.CONNECT_STATE_DISCONNECTED) {
            mainHandler.removeCallbacks(resetAckFallbackRunnable);
            if (waitingDisconnect) {
                waitingDisconnect = false;
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (running) {
                            startScan();
                        }
                    }
                }, SCAN_START_DELAY_MS);
            } else {
                // 复位等待阶段之外的断开：扫描重连阶段的连接尝试失败（如GATT连上又被戒指断开）
                // 或轮内意外断开，间隔几秒重新扫描重连，避免流程卡死
                mainHandler.removeCallbacks(reconnectScanRunnable);
                addLog("连接断开（非复位等待阶段），间隔" + (RECONNECT_RETRY_DELAY_MS / 1000) + "s后重新扫描重连");
                mainHandler.postDelayed(reconnectScanRunnable, RECONNECT_RETRY_DELAY_MS);
            }
        }
    }

    @Override
    public void timeOut(String cmd) {
        addLog("指令超时: " + cmd);
    }

    @Override
    public void saveData(String str_data) {
        // SDK指令日志已写 command.txt，此处不重复处理
    }

    private String connectStateText(int code) {
        switch (code) {
            case BLEService.CONNECT_STATE_GATT_CONNECTING: return "GATT通道连接中";
            case BLEService.CONNECT_STATE_GATT_CONNECTED: return "GATT通道已连接";
            case BLEService.CONNECT_STATE_SERVICE_CONNECTING: return "设备服务连接中";
            case BLEService.CONNECT_STATE_SERVICE_CONNECTED: return "设备服务已连接";
            case BLEService.CONNECT_STATE_WRITE_CONNECTING: return "写入Character连接中";
            case BLEService.CONNECT_STATE_RESPOND_CONNECTING: return "响应Character连接中";
            case BLEService.CONNECT_STATE_SUCCESS: return "连接成功，等待输入指令";
            case BLEService.CONNECT_STATE_SERVICE_DISCONNECTED: return "设备服务连接失败";
            case BLEService.CONNECT_STATE_WRITE_DISCONNECTED: return "写入Character连接失败";
            case BLEService.CONNECT_STATE_RESPOND_DISCONNECTED: return "响应Character连接失败";
            case BLEService.CONNECT_STATE_DISCONNECTED: return "断开";
            default: return "未知状态";
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        running = false;
        sTesting = false;
        LmAPILite.removeWLSCmdListener(this);
        mainHandler.removeCallbacksAndMessages(null);
        BLEUtils.stopLeScan(this, leScanCallback);
    }
}
