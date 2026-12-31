package com.lomo.demo.activity;

import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.ScrollingMovementMethod;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.lm.sdk.LmAPILite;
import com.lm.sdk.lmApiInter.IConfigVibrationControlListenerLite;
import com.lm.sdk.lmApiInter.ILinearMotorCountListenerLite;
import com.lm.sdk.lmApiInter.ILinearMotorCountdownListenerLite;
import com.lm.sdk.lmApiInter.ILinearMotorTargetListenerLite;
import com.lm.sdk.lmApiInter.ILuckyNumberListenerLite;
import com.lm.sdk.lmApiInter.IMinCountIntervalListenerLite;
import com.lm.sdk.lmApiInter.ITimestampCountListenerLite;
import com.lm.sdk.lmApiInter.IVibrationConfigListenerLite;
import com.lm.sdk.lmApiInter.IVibrationControlListenerLite;
import com.lomo.demo.R;
import com.lomo.demo.base.BaseActivity;
import com.lomo.demo.utils.CmdLogManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 线性马达测试Activity（cmd=0x83）
 * 包含振动配置、目标值、计数值的测试
 * 光之萤火：立即振动按配置(0x0C)、停止振动(0x0D)、最小计数间隔(0x0E/0x0F)
 */
public class LinearMotorActivity extends BaseActivity implements View.OnClickListener {

    public String TAG = getClass().getSimpleName();
    TextView tv_result;
    EditText etTargetValue;
    /** 按配置振动的配置下标输入框（光之萤火） */
    EditText etVibrationConfigIndex;
    /** 最小计数间隔输入框，取值12~15（光之萤火） */
    EditText etMinCountInterval;
    /** 幸运数字输入框，21个逗号分隔（0-65535，光之萤火） */
    EditText etLuckyNumbers;
    /** 倒计时时长输入框，单位10min，0-254（0xFF非法，光之萤火） */
    EditText etCountdownTime;
    /** 倒计时步骤输入框，"索引,延时"扁平逗号对，如3,2,5,1,7,0=3步（光之萤火） */
    EditText etCountdownSteps;
    /** 振动配置动态行容器 */
    LinearLayout llVibrationConfigRows;
    /** 振动配置行容器外层滚动视图 */
    ScrollView svVibrationConfigRows;
    /** 每行振动配置的两个输入框（强度、时间），与行视图一一对应 */
    private final List<EditText[]> configRowViews = new ArrayList<>();
    private static final int MAX_CONFIG_ROWS = 20;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_linear_motor);

        tv_result = findViewById(R.id.tv_result);
        bindDataAreaButtons(tv_result);
        //标题栏"查看日志"：全局指令日志对话框
        findViewById(R.id.tv_cmd_log_btn).setOnClickListener(this);
        etTargetValue = findViewById(R.id.et_target_value);
        etVibrationConfigIndex = findViewById(R.id.et_vibration_config_index);
        etMinCountInterval = findViewById(R.id.et_min_count_interval);
        llVibrationConfigRows = findViewById(R.id.ll_vibration_config_rows);
        svVibrationConfigRows = findViewById(R.id.sv_vibration_config_rows);

        // 振动配置
        findViewById(R.id.bt_get_vibration_config).setOnClickListener(this);
        findViewById(R.id.bt_set_vibration_config).setOnClickListener(this);
        findViewById(R.id.bt_add_vibration_config_row).setOnClickListener(this);
        // 默认添加2行
        addVibrationConfigRow(100, 20);
        addVibrationConfigRow(150, 10);
        // 立即振动和停止振动
        findViewById(R.id.bt_immediate_vibration).setOnClickListener(this);
        findViewById(R.id.bt_stop_vibration).setOnClickListener(this);
        // 目标值
        findViewById(R.id.bt_get_target).setOnClickListener(this);
        findViewById(R.id.bt_set_target).setOnClickListener(this);
        // 计数值
        findViewById(R.id.bt_get_count).setOnClickListener(this);
        findViewById(R.id.bt_clear_count).setOnClickListener(this);
        // 计数值监听
        findViewById(R.id.bt_set_count_listener).setOnClickListener(this);
        // 光之萤火：按配置振动、最小计数间隔
        findViewById(R.id.bt_immediate_vibration_by_config).setOnClickListener(this);
        findViewById(R.id.bt_stop_vibration_by_config).setOnClickListener(this);
        findViewById(R.id.bt_set_min_count_interval).setOnClickListener(this);
        findViewById(R.id.bt_get_min_count_interval).setOnClickListener(this);
        // 光之萤火：幸运数字、时间戳累计计数次数
        etLuckyNumbers = findViewById(R.id.et_lucky_numbers);
        findViewById(R.id.bt_set_lucky_number).setOnClickListener(this);
        findViewById(R.id.bt_get_lucky_number).setOnClickListener(this);
        findViewById(R.id.bt_get_timestamp_count).setOnClickListener(this);
        // 光之萤火：倒计时震动序列（2026-12-30新增）
        etCountdownTime = findViewById(R.id.et_countdown_time);
        etCountdownSteps = findViewById(R.id.et_countdown_steps);
        findViewById(R.id.bt_set_countdown).setOnClickListener(this);
        findViewById(R.id.bt_clear_countdown).setOnClickListener(this);
        findViewById(R.id.bt_get_countdown).setOnClickListener(this);
        findViewById(R.id.bt_test_play_countdown).setOnClickListener(this);
    }

    /**
     * 动态添加一行振动配置输入（强度 + 时间 + 删除按钮）
     */
    private void addVibrationConfigRow(int defaultIntensity, int defaultTime) {
        if (configRowViews.size() >= MAX_CONFIG_ROWS) {
            postView("\n最多添加" + MAX_CONFIG_ROWS + "组配置");
            return;
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp2px(2);
        row.setLayoutParams(rowLp);

        int index = configRowViews.size();

        TextView label = new TextView(this);
        label.setText("配置" + index + ":");
        label.setTextSize(12);
        row.addView(label);

        EditText etIntensity = new EditText(this);
        etIntensity.setHint("强度0~255");
        etIntensity.setInputType(InputType.TYPE_CLASS_NUMBER);
        etIntensity.setText(String.valueOf(defaultIntensity));
        etIntensity.setTextSize(12);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        etIntensity.setLayoutParams(etLp);
        row.addView(etIntensity);

        EditText etTime = new EditText(this);
        etTime.setHint("时间(5ms)");
        etTime.setInputType(InputType.TYPE_CLASS_NUMBER);
        etTime.setText(String.valueOf(defaultTime));
        etTime.setTextSize(12);
        etTime.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        row.addView(etTime);

        Button btDelete = new Button(this);
        btDelete.setText("－");
        btDelete.setTextSize(12);
        btDelete.setTextColor(getResources().getColor(R.color.white));
        btDelete.setBackgroundResource(R.drawable.button_bg_state);
        btDelete.setOnClickListener(v -> removeVibrationConfigRow(row, etIntensity, etTime));
        row.addView(btDelete);

        llVibrationConfigRows.addView(row);
        configRowViews.add(new EditText[]{etIntensity, etTime});

        // 等待布局完成后滚动到底部，让用户看到新增的行
        svVibrationConfigRows.post(() -> svVibrationConfigRows.fullScroll(View.FOCUS_DOWN));
    }

    /**
     * 删除一行振动配置
     */
    private void removeVibrationConfigRow(LinearLayout row, EditText etIntensity, EditText etTime) {
        llVibrationConfigRows.removeView(row);
        for (int i = 0; i < configRowViews.size(); i++) {
            EditText[] pair = configRowViews.get(i);
            if (pair[0] == etIntensity && pair[1] == etTime) {
                configRowViews.remove(i);
                break;
            }
        }
    }

    private int dp2px(int dp) {
        return (int) (getResources().getDisplayMetrics().density * dp + 0.5f);
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();

        // ==================== 标题栏"查看日志" ====================
        if (id == R.id.tv_cmd_log_btn) {
            CmdLogManager.getInstance().show(this);
        }

        // ==================== 添加振动配置输入行 ====================
        if (id == R.id.bt_add_vibration_config_row) {
            addVibrationConfigRow(100, 20);
        }

        // ==================== 读取振动配置（Subcmd=0x06）====================
        if (id == R.id.bt_get_vibration_config) {
            postView("\n读取振动配置");
            LmAPILite.GET_VIBRATION_CONFIG(new IVibrationConfigListenerLite() {
                @Override
                public void getVibrationConfigResult(int configCount, List<int[]> configs) {
                    postView("\n振动配置数量: " + configCount);
                    for (int i = 0; i < configs.size(); i++) {
                        postView("\n  配置" + i + ": 强度=" + configs.get(i)[0] + ", 时间=" + (configs.get(i)[1] * 5) + "ms");
                    }
                }

                @Override
                public void setVibrationConfigResult(boolean success) {
                    // 读取操作不会触发此回调
                }
            });
        }

        // ==================== 设置振动配置（Subcmd=0x07）====================
        if (id == R.id.bt_set_vibration_config) {
            postView("\n设置振动配置");
            if (configRowViews.isEmpty()) {
                postView("\n请先添加至少1组配置");
                return;
            }
            List<int[]> configList = new ArrayList<>();
            for (EditText[] pair : configRowViews) {
                int intensity = TextUtils.isEmpty(pair[0].getText()) ? 0 : Integer.parseInt(pair[0].getText().toString());
                int time = TextUtils.isEmpty(pair[1].getText()) ? 0 : Integer.parseInt(pair[1].getText().toString());
                configList.add(new int[]{intensity, time});
            }

            LmAPILite.SET_VIBRATION_CONFIG(configList, new IVibrationConfigListenerLite() {
                @Override
                public void getVibrationConfigResult(int configCount, List<int[]> configs) {
                    // 设置操作不会触发此回调
                }

                @Override
                public void setVibrationConfigResult(boolean success) {
                    postView("\n设置振动配置结果: " + (success ? "成功" : "失败"));
                }
            });
        }

        // ==================== 立即振动（Subcmd=0x04）====================
        if (id == R.id.bt_immediate_vibration) {
            postView("\n立即振动（强力振动）");
            LmAPILite.IMMEDIATE_VIBRATION(0x01, new IVibrationControlListenerLite() {
                @Override
                public void onImmediateVibrationResult(boolean success) {
                    postView("\n立即振动结果: " + (success ? "成功" : "失败"));
                }

                @Override
                public void onStopVibrationResult(boolean success) {
                    // 立即振动不会触发此回调
                }
            });
        }

        // ==================== 停止振动（Subcmd=0x05）====================
        if (id == R.id.bt_stop_vibration) {
            postView("\n停止振动");
            LmAPILite.STOP_VIBRATION(new IVibrationControlListenerLite() {
                @Override
                public void onImmediateVibrationResult(boolean success) {
                    // 停止振动不会触发此回调
                }

                @Override
                public void onStopVibrationResult(boolean success) {
                    postView("\n停止振动结果: " + (success ? "成功" : "失败"));
                }
            });
        }

        // ==================== 读取目标值（Subcmd=0x08）====================
        if (id == R.id.bt_get_target) {
            postView("\n读取目标值");
            LmAPILite.GET_LINEAR_MOTOR_TARGET(new ILinearMotorTargetListenerLite() {
                @Override
                public void getTargetResult(int target) {
                    postView("\n目标值: " + target);
                }

                @Override
                public void setTargetResult(boolean success) {
                    // 读取操作不会触发此回调
                }
            });
        }

        // ==================== 设置目标值（Subcmd=0x09）====================
        if (id == R.id.bt_set_target) {
            postView("\n设置目标值");
            int target = TextUtils.isEmpty(etTargetValue.getText()) ? 500 : Integer.parseInt(etTargetValue.getText().toString());  // uint32_t 目标值

            LmAPILite.SET_LINEAR_MOTOR_TARGET(target, new ILinearMotorTargetListenerLite() {
                @Override
                public void getTargetResult(int target) {
                    // 设置操作不会触发此回调
                }

                @Override
                public void setTargetResult(boolean success) {
                    postView("\n设置目标值结果: " + (success ? "成功" : "失败"));
                }
            });
        }

        // ==================== 读取计数值（Subcmd=0x0A）====================
        if (id == R.id.bt_get_count) {
            postView("\n读取计数值");
            LmAPILite.GET_LINEAR_MOTOR_COUNT(new ILinearMotorCountListenerLite() {
                @Override
                public void onCountResult(int count) {
                    postView("\n计数值: " + count);
                }

                @Override
                public void onClearResult(boolean success) {
                    // 读取操作不会触发此回调
                }
            });
        }

        // ==================== 清空计数值（Subcmd=0x0B）====================
        if (id == R.id.bt_clear_count) {
            postView("\n清空计数值");
            LmAPILite.CLEAR_LINEAR_MOTOR_COUNT(new ILinearMotorCountListenerLite() {
                @Override
                public void onCountResult(int count) {
                    // 清空操作不会触发此回调
                }

                @Override
                public void onClearResult(boolean success) {
                    postView("\n清空计数值结果: " + (success ? "成功" : "失败"));
                }
            });
        }

        // ==================== 设置计数值监听器（接收实时推送）====================
        if (id == R.id.bt_set_count_listener) {
            postView("\n设置计数值监听器（接收实时推送）");
            LmAPILite.SET_LINEAR_MOTOR_COUNT_LISTENER(new ILinearMotorCountListenerLite() {
                @Override
                public void onCountResult(int count) {
                    postView("\n[实时推送] 计数值: " + count);
                }

                @Override
                public void onClearResult(boolean success) {
                    // 监听器不会触发此回调
                }
            });
        }

        // ==================== 立即振动（按配置，Subcmd=0x0C）-光之萤火 ====================
        if (id == R.id.bt_immediate_vibration_by_config) {
            int configIndex = TextUtils.isEmpty(etVibrationConfigIndex.getText()) ? 0 : Integer.parseInt(etVibrationConfigIndex.getText().toString());
            postView("\n立即振动（按第" + configIndex + "个配置）");
            LmAPILite.IMMEDIATE_VIBRATION_BY_CONFIG(configIndex, new IConfigVibrationControlListenerLite() {
                @Override
                public void onConfigImmediateVibrationResult(boolean success) {
                    postView("\n立即振动（按配置）结果: " + (success ? "成功" : "失败"));
                }

                @Override
                public void onConfigStopVibrationResult(boolean success) {
                    // 立即振动不会触发此回调
                }
            });
        }

        // ==================== 停止振动（Subcmd=0x0D）-光之萤火 ====================
        if (id == R.id.bt_stop_vibration_by_config) {
            postView("\n停止振动（按配置）");
            LmAPILite.STOP_VIBRATION_BY_CONFIG(new IConfigVibrationControlListenerLite() {
                @Override
                public void onConfigImmediateVibrationResult(boolean success) {
                    // 停止振动不会触发此回调
                }

                @Override
                public void onConfigStopVibrationResult(boolean success) {
                    postView("\n停止振动（按配置）结果: " + (success ? "成功" : "失败"));
                }
            });
        }

        // ==================== 配置最小计数间隔（Subcmd=0x0E）-光之萤火 ====================
        if (id == R.id.bt_set_min_count_interval) {
            int interval = TextUtils.isEmpty(etMinCountInterval.getText()) ? 12 : Integer.parseInt(etMinCountInterval.getText().toString());
            if (interval < 12 || interval > 100) {
                postView("\n最小计数间隔取值范围为12~100");
                return;
            }
            postView("\n配置最小计数间隔: " + interval);
            LmAPILite.SET_MIN_COUNT_INTERVAL(interval, new IMinCountIntervalListenerLite() {
                @Override
                public void setMinCountIntervalResult(boolean success) {
                    postView("\n配置最小计数间隔结果: " + (success ? "成功" : "失败"));
                }

                @Override
                public void getMinCountIntervalResult(int interval) {
                    // 配置操作不会触发此回调
                }
            });
        }

        // ==================== 读取最小计数间隔（Subcmd=0x0F）-光之萤火 ====================
        if (id == R.id.bt_get_min_count_interval) {
            postView("\n读取最小计数间隔");
            LmAPILite.GET_MIN_COUNT_INTERVAL(new IMinCountIntervalListenerLite() {
                @Override
                public void setMinCountIntervalResult(boolean success) {
                    // 读取操作不会触发此回调
                }

                @Override
                public void getMinCountIntervalResult(int interval) {
                    postView("\n最小计数间隔: " + interval);
                }
            });
        }

        // ==================== 设置21个幸运数字（Subcmd=0x10）-光之萤火 ====================
        if (id == R.id.bt_set_lucky_number) {
            // 解析输入框：21个逗号分隔的数字（0-65535，uint16）
            String input = etLuckyNumbers.getText().toString().trim();
            if (TextUtils.isEmpty(input)) {
                postView("\n请先输入21个幸运数字（0-65535，逗号分隔）");
                return;
            }
            String[] parts = input.split(",");
            if (parts.length != 21) {
                postView("\n输入错误：需要21个数字，逗号分隔，当前" + parts.length + "个");
                return;
            }
            int[] luckyNumbers = new int[21];
            try {
                for (int i = 0; i < parts.length; i++) {
                    int value = Integer.parseInt(parts[i].trim());
                    if (value < 0 || value > 65535) {
                        postView("\n输入错误：第" + (i + 1) + "个数字" + value + "超出0-65535范围");
                        return;
                    }
                    luckyNumbers[i] = value;
                }
            } catch (NumberFormatException e) {
                postView("\n输入错误：存在非法数字，请检查格式");
                return;
            }
            postView("\n设置21个幸运数字: " + input);
            LmAPILite.SET_LUCKY_NUMBERS(luckyNumbers, new ILuckyNumberListenerLite() {
                @Override
                public void onSetLuckyNumberResult(boolean success) {
                    postView("\n设置幸运数字结果: " + (success ? "成功" : "失败"));
                }

                @Override
                public void onGetLuckyNumberResult(int[] luckyNumbers) {
                    // 设置操作不会触发此回调
                }
            });
        }

        // ==================== 读取21个幸运数字（Subcmd=0x11）-光之萤火 ====================
        if (id == R.id.bt_get_lucky_number) {
            postView("\n读取21个幸运数字");
            LmAPILite.GET_LUCKY_NUMBERS(new ILuckyNumberListenerLite() {
                @Override
                public void onSetLuckyNumberResult(boolean success) {
                    // 读取操作不会触发此回调
                }

                @Override
                public void onGetLuckyNumberResult(int[] luckyNumbers) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < luckyNumbers.length; i++) {
                        if (i > 0) {
                            sb.append(",");
                        }
                        sb.append(luckyNumbers[i]);
                    }
                    postView("\n幸运数字(" + luckyNumbers.length + "个): " + sb);
                }
            });
        }

        // ==================== 获取时间戳累计计数次数（0x36/0x31）-光之萤火定制 ====================
        if (id == R.id.bt_get_timestamp_count) {
            postView("\n获取时间戳累计计数次数");
            LmAPILite.GET_TIMESTAMP_COUNT(new ITimestampCountListenerLite() {
                @Override
                public void onGetTimestampCountResult(int count, long[] timestamps, int[] counts) {
                    postView("\n时间戳累计计数次数（" + count + "套）:");
                    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA);
                    for (int i = 0; i < count; i++) {
                        postView("\n[" + (i + 1) + "] " + sdf.format(new java.util.Date(timestamps[i] * 1000)) + " → " + counts[i] + "次");
                    }
                }
            });
        }

        // ==================== 设置倒计时震动序列（Subcmd=0x12）-光之萤火（2026-12-30新增，下同） ====================
        if (id == R.id.bt_set_countdown) {
            // 输入框：et_countdown_time=倒计时时长（10min单位）；et_countdown_steps="索引,延时"扁平逗号对（如3,2,5,1,7,0=3步）
            String timeInput = etCountdownTime.getText().toString().trim();
            String stepsInput = etCountdownSteps.getText().toString().trim();
            if (TextUtils.isEmpty(timeInput)) {
                postView("\n请先输入倒计时时长（10min单位，0-254，0xFF非法）");
                return;
            }
            int time;
            try {
                time = Integer.parseInt(timeInput);
            } catch (NumberFormatException e) {
                postView("\n倒计时时长格式错误");
                return;
            }
            if (time < 0 || time > 254) {
                postView("\n倒计时时长超出0-254范围（0xFF非法，10min单位）");
                return;
            }
            int[] steps;
            if (TextUtils.isEmpty(stepsInput)) {
                // steps留空 = 清空/关闭倒计时（n=0，固件不带time与步骤字节）
                steps = null;
                postView("\n设置倒计时震动序列: steps留空→清空/关闭倒计时（n=0）");
            } else {
                String[] parts = stepsInput.split(",");
                if (parts.length % 2 != 0) {
                    postView("\n输入错误：步骤需为\"索引,延时\"逗号对，当前" + parts.length + "个数字不成对");
                    return;
                }
                int n = parts.length / 2;
                if (n > 20) {
                    postView("\n输入错误：步骤数最多20，当前" + n + "步");
                    return;
                }
                steps = new int[n];
                try {
                    for (int i = 0; i < n; i++) {
                        int index = Integer.parseInt(parts[i * 2].trim());
                        int delay = Integer.parseInt(parts[i * 2 + 1].trim());
                        if (index < 1 || index > 20) {
                            postView("\n输入错误：第" + (i + 1) + "步索引" + index + "需为1~20（非0）");
                            return;
                        }
                        if (delay < 0 || delay > 7) {
                            postView("\n输入错误：第" + (i + 1) + "步延时" + delay + "超出0-7范围（×500ms）");
                            return;
                        }
                        // 步骤编码：bit4-0=震动配置索引，bit7-5=该步骤完成后延时（×500ms）
                        steps[i] = ((delay & 0x07) << 5) | (index & 0x1F);
                    }
                } catch (NumberFormatException e) {
                    postView("\n输入错误：存在非法数字，请检查格式");
                    return;
                }
                postView("\n设置倒计时震动序列: time=" + time + "(×10min), 步骤数=" + n);
            }
            LmAPILite.SET_LINEAR_MOTOR_COUNTDOWN(time, steps, new ILinearMotorCountdownListenerLite() {
                @Override
                public void onSetCountdownResult(boolean success) {
                    postView("\n设置倒计时震动序列结果: " + (success ? "成功" : "失败"));
                }

                @Override
                public void onGetCountdownResult(int time, int[] steps) {
                    // 设置操作不会触发此回调
                }

                @Override
                public void onTestPlayResult(boolean success) {
                    // 设置操作不会触发此回调
                }
            });
        }

        // ==================== 清空/关闭倒计时（Subcmd=0x12，n=0） ====================
        if (id == R.id.bt_clear_countdown) {
            postView("\n清空/关闭倒计时（n=0）");
            LmAPILite.SET_LINEAR_MOTOR_COUNTDOWN(0, null, new ILinearMotorCountdownListenerLite() {
                @Override
                public void onSetCountdownResult(boolean success) {
                    postView("\n清空/关闭倒计时结果: " + (success ? "成功" : "失败"));
                }

                @Override
                public void onGetCountdownResult(int time, int[] steps) {
                    // 清空操作不会触发此回调
                }

                @Override
                public void onTestPlayResult(boolean success) {
                    // 清空操作不会触发此回调
                }
            });
        }

        // ==================== 读取倒计时震动序列（Subcmd=0x13） ====================
        if (id == R.id.bt_get_countdown) {
            postView("\n读取倒计时震动序列");
            LmAPILite.GET_LINEAR_MOTOR_COUNTDOWN(new ILinearMotorCountdownListenerLite() {
                @Override
                public void onSetCountdownResult(boolean success) {
                    // 读取操作不会触发此回调
                }

                @Override
                public void onGetCountdownResult(int time, int[] steps) {
                    // time<0或steps空 = 未设置/已清空
                    if (time < 0 || steps == null || steps.length == 0) {
                        postView("\n倒计时震动序列: 未设置/已清空");
                        return;
                    }
                    // 解码步骤：索引=steps[i]&0x1F，延时=(steps[i]>>5)&0x07再×500ms
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < steps.length; i++) {
                        int index = steps[i] & 0x1F;
                        int delay = (steps[i] >> 5) & 0x07;
                        if (i > 0) {
                            sb.append(", ");
                        }
                        sb.append("配置").append(index).append("延时").append(delay * 500).append("ms");
                    }
                    postView("\n倒计时震动序列: time=" + time + "(×10min), " + steps.length + "步: " + sb);
                }

                @Override
                public void onTestPlayResult(boolean success) {
                    // 读取操作不会触发此回调
                }
            });
        }

        // ==================== 测试播放倒计时震动序列（Subcmd=0x14） ====================
        if (id == R.id.bt_test_play_countdown) {
            postView("\n测试播放倒计时震动序列（按KV中序列立即播放）");
            LmAPILite.TEST_LINEAR_MOTOR_COUNTDOWN(new ILinearMotorCountdownListenerLite() {
                @Override
                public void onSetCountdownResult(boolean success) {
                    // 测试播放不会触发此回调
                }

                @Override
                public void onGetCountdownResult(int time, int[] steps) {
                    // 测试播放不会触发此回调
                }

                @Override
                public void onTestPlayResult(boolean success) {
                    postView("\n测试播放倒计时震动序列结果: " + (success ? "成功（已立即播放）" : "失败"));
                }
            });
        }
    }

    /**
     * 打印日志到界面
     */
    public void postView(String value) {
        tv_result.setMovementMethod(ScrollingMovementMethod.getInstance());
        tv_result.setScrollbarFadingEnabled(false);
        tv_result.append(value);
        int scrollAmount = tv_result.getLayout().getLineTop(tv_result.getLineCount()) - tv_result.getHeight();
        if (scrollAmount > 0)
            tv_result.scrollTo(0, scrollAmount);
        else
            tv_result.scrollTo(0, 0);
    }
}
