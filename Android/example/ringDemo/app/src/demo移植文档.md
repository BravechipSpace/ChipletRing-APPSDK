# demo移植文档

> 本文档是 **SDK demo 移植总文档**：本项目 `app` 模块（demo）演示了 SDK 全部协议的调用方式，其他引用本项目生成的 SDK（aar）的项目，可按本文档同步实现需要的协议功能。
> 每次协议新增/修改后，对应的 demo 修改会按"协议批次"追加到本文档相应章节，并在文末修改记录中登记。
> 各批次协议详细说明见对应文档（如 [《辉扬定制协议.md》](../blelibrary/src/main/java/com/lm/sdk/辉扬定制协议.md)、《新增协议方法文档.md》、《aivela定制协议.md》等）。

## 修改记录（全局）

| 日期 | 协议批次 | 修改内容 |
|------|---------|---------|
| 2026-11-09 | 辉扬定制（0x81 密钥鉴权） | 新增设备密钥鉴权（0x81/0x9）、查授权状态（0x81/0xA）协议及 `IDeviceKeyAuthListenerLite` 接口；新增 DeviceKeyAuthActivity 测试页面，TestActivity 添加"密钥鉴权(0x81)"入口按钮 |
| 2026-12-03 | 光之萤火（0x83 幸运数字 / 0x36 时间戳计数） | 新增设置/读取21个幸运数字（0x83/0x10、0x83/0x11）与获取时间戳累计计数次数（0x36/0x31）协议，详见"二、光之萤火协议"；`ILuckyNumberListenerLite`、`ITimestampCountListenerLite` 接口；LinearMotorActivity 新增幸运数字输入行+3个测试按钮，显示区固定300dp、按钮区改为可滑动防挤压 |
| 2026-12-25 | 内部复位循环测试（0x11/0x00 + 0xF2/0x09） | **仅 demo 新增，SDK 零改动**：新增 InternalTestActivity 循环测试页（读版本号→复位→断连→扫描→重连自动循环），TestActivity 添加入口按钮，详见"三、内部复位循环测试页"；日志同步保存 `LM/internal_test.txt` |
| 2026-12-29 | 广播通用扩展字节解析（SDK 1.8.15） | 广播厂商自定义数据尾部新增扩展字节（佰屹定制：索引8=颜色、9=圈号、10=充电状态）按广播长度渐进解析，`BleDeviceInfo`/`DeviceBean` 新增 `extByte1/2/3`（默认-1），原始值透传语义由固件定义；扫描过滤 `isNeedRing`/`getBleDeviceInfoWhenBleScan` 新增长度白名单重载（默认8/9行为不变），佰屹11字节、1.23.x 13字节等定制扩展广播可放行，详见"四、广播通用扩展字节解析" |
| 2026-12-30 | 光之萤火倒计时震动序列（SDK 1.8.16） | 新增线性马达倒计时震动序列协议（0x83/0x12 设置：Data 1(n=0清空)或2+n字节 [0]步骤数 [1]time 10min单位 [2..]步骤编码；0x83/0x13 读取；0x83/0x14 测试播放），`SET_LINEAR_MOTOR_COUNTDOWN` / `GET_LINEAR_MOTOR_COUNTDOWN` / `TEST_LINEAR_MOTOR_COUNTDOWN` 三方法 + `ILinearMotorCountdownListenerLite` 接口（onSet/onGet/onTestPlay，步骤编码 bit4-0 索引、bit7-5 延时×500ms）；固件校验规则（索引非0、中间步延时1~7、最后步延时0、time≠0xFF）SDK 透传不校验；LinearMotorActivity 新增 time/steps 输入行与设置/清空/读取/测试播放 4 按钮，详见"二、光之萤火协议" |

---

## 一、辉扬定制协议（0x81 密钥鉴权 / 0x83 线性马达 / 0x84 Touch控制）

### 1.1 SDK 依赖清单（其他项目需同步的 SDK 修改）

#### 1. 新增文件

**`blelibrary/src/main/java/com/lm/sdk/lmApiInter/IDeviceKeyAuthListenerLite.java`**（全文）：

```java
package com.lm.sdk.lmApiInter;

/**
 * 设备密钥鉴权监听器（cmd=0x81）-辉扬使用
 * Subcmd=0x9：设备密钥鉴权；Subcmd=0xA：查授权状态
 */
public interface IDeviceKeyAuthListenerLite {
    /**
     * 设备密钥鉴权结果（Subcmd=0x9）
     *
     * @param success true-成功，false-失败
     * @param key     成功时回传的原密钥，失败时为null
     */
    void onDeviceKeyAuthResult(boolean success, String key);

    /**
     * 授权状态结果（Subcmd=0xA）
     *
     * @param authorized true-已授权，false-未授权
     */
    void onAuthStatusResult(boolean authorized);
}
```

#### 2. 修改文件：`blelibrary/src/main/java/com/lm/sdk/LmAPILite.java`

**a. import 区新增**（`ITouchControlListenerLite` import 之后）：

```java
import com.lm.sdk.lmApiInter.IDeviceKeyAuthListenerLite;
```

**b. 监听器字段区新增**（`iTouchControlListenerLite` 字段之后）：

```java
    /** 设备密钥鉴权监听器（cmd=0x81, subcmd=0x9/0xA）-辉扬使用 */
    private static IDeviceKeyAuthListenerLite iDeviceKeyAuthListenerLite;
```

**c. 响应路由修改**（`case CMD_APP_AUTH:` 分支，原为直接调用 `handleGoMoreKey`）：

```java
                case CMD_APP_AUTH:
                    if (data[3] == 0x9 || data[3] == 0xA) {
                        // ==== 辉扬定制：设备密钥鉴权（Subcmd=0x9）/查授权状态（Subcmd=0xA）====
                        handleDeviceKeyAuth(data);
                    } else {
                        handleGoMoreKey(data, data[3]);
                    }
                    break;
```

**d. 辉扬方法区新增**（`WAKEUP_TOUCH()` 方法之后）：

```java
    /**
     * 设备密钥鉴权（辉扬）（0x81，Subcmd=0x9）
     * Data: 密钥字节（长度key_len）
     * 返回Data: 1+key_len字节
     *   [0]: 状态 0-成功（随后回传原密钥），1-失败
     *
     * @param key      密钥字符串
     * @param listener 回调监听器
     */
    public static void SET_DEVICE_KEY_AUTH(String key, IDeviceKeyAuthListenerLite listener) {
        iDeviceKeyAuthListenerLite = listener;
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        byte[] data = new byte[1 + keyBytes.length];
        data[0] = 0x09;
        System.arraycopy(keyBytes, 0, data, 1, keyBytes.length);
        SEND_CMD(convertToBytes(0x81, data));
    }

    /**
     * 查授权状态（辉扬）（0x81，Subcmd=0xA）
     * Data: 1字节占位
     * 返回Data: 1字节
     *   [0]: 0-授权，1-未授权
     *
     * @param listener 回调监听器
     */
    public static void GET_AUTH_STATUS(IDeviceKeyAuthListenerLite listener) {
        iDeviceKeyAuthListenerLite = listener;
        SEND_CMD(convertToBytes(0x81, new byte[]{0x0A, 0x00}));
    }

    /**
     * 辉扬定制：设备密钥鉴权/查授权状态响应解析（cmd=0x81）
     * Subcmd=0x9：[0]状态（0成功，随后回传原密钥；1失败）
     * Subcmd=0xA：[0]授权状态（0授权，1未授权）
     */
    private static void handleDeviceKeyAuth(byte[] data) {
        if (iDeviceKeyAuthListenerLite == null || data.length <= 4) {
            return;
        }
        int subcmd = data[3] & 0xFF;
        if (subcmd == 0x9) {
            boolean success = data[4] == 0;
            String key = null;
            if (success && data.length > 5) {
                byte[] keyBytes = new byte[data.length - 5];
                System.arraycopy(data, 5, keyBytes, 0, keyBytes.length);
                key = new String(keyBytes, StandardCharsets.UTF_8);
            }
            iDeviceKeyAuthListenerLite.onDeviceKeyAuthResult(success, key);
        } else if (subcmd == 0xA) {
            iDeviceKeyAuthListenerLite.onAuthStatusResult(data[4] == 0);
        }
    }
```

> 注：`LmAPILite.java` 需已有 `import java.nio.charset.StandardCharsets;`（文件中已存在，若移植到旧版本需确认）。

### 1.2 SDK 调用示例（其他项目直接使用）

> 辉扬 0x81 密钥鉴权协议调用示例。

#### 1. 设备密钥鉴权（0x81，Subcmd=0x9）

```java
LmAPILite.SET_DEVICE_KEY_AUTH("your_device_key", new IDeviceKeyAuthListenerLite() {
    @Override
    public void onDeviceKeyAuthResult(boolean success, String key) {
        // success: true-成功（key为回传的原密钥），false-失败（key为null）
        Log.d("DeviceKeyAuth", "密钥鉴权: " + (success ? "成功，回传密钥:" + key : "失败"));
    }

    @Override
    public void onAuthStatusResult(boolean authorized) {
        // 鉴权操作不会触发此回调
    }
});
```

#### 2. 查授权状态（0x81，Subcmd=0xA）

```java
LmAPILite.GET_AUTH_STATUS(new IDeviceKeyAuthListenerLite() {
    @Override
    public void onDeviceKeyAuthResult(boolean success, String key) {
        // 查询操作不会触发此回调
    }

    @Override
    public void onAuthStatusResult(boolean authorized) {
        // authorized: true-已授权，false-未授权
        Log.d("DeviceKeyAuth", "授权状态: " + (authorized ? "已授权" : "未授权"));
    }
});
```

### 1.3 demo 修改清单

| 文件 | 修改内容 |
|------|---------|
| `app/src/main/java/com/lomo/demo/activity/DeviceKeyAuthActivity.java` | **新增**：设备密钥鉴权测试页面（密钥输入框 + 密钥鉴权/查授权状态按钮） |
| `app/src/main/res/layout/activity_device_key_auth.xml` | **新增**：测试页面布局 |
| `app/src/main/java/com/lomo/demo/activity/TestActivity.java` | 新增"密钥鉴权(0x81)"入口按钮注册及跳转 |
| `app/src/main/res/layout/activity_test.xml` | 新增"密钥鉴权(0x81)"入口按钮 |
| `app/src/main/AndroidManifest.xml` | 注册 DeviceKeyAuthActivity |

> 入口：TestActivity → "密钥鉴权(0x81)"按钮跳转 DeviceKeyAuthActivity。

### 1.4 demo 修改详情

#### 1. DeviceKeyAuthActivity.java（新增文件全文）

```java
package com.lomo.demo.activity;

import android.os.Bundle;
import android.text.TextUtils;
import android.text.method.ScrollingMovementMethod;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import android.view.View;

import com.lm.sdk.LmAPILite;
import com.lm.sdk.lmApiInter.IDeviceKeyAuthListenerLite;

import com.lomo.demo.R;
import com.lomo.demo.base.BaseActivity;

/**
 * 设备密钥鉴权Activity（cmd=0x81）-辉扬使用
 * 包含：设备密钥鉴权(0x9)、查授权状态(0xA)
 */
public class DeviceKeyAuthActivity extends BaseActivity implements View.OnClickListener {
    TextView tv_result;
    /** 设备密钥输入框（0x81/0x9设备密钥鉴权）-辉扬 */
    EditText etDeviceKey;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_device_key_auth);

        tv_result = findViewById(R.id.tv_result);
        etDeviceKey = findViewById(R.id.et_device_key);

        findViewById(R.id.bt_set_device_key).setOnClickListener(this);
        findViewById(R.id.bt_get_auth_status).setOnClickListener(this);
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();

        // ==================== 设备密钥鉴权（Subcmd=0x9）====================
        if (id == R.id.bt_set_device_key) {
            if (TextUtils.isEmpty(etDeviceKey.getText())) {
                postView("\n请输入设备密钥");
                return;
            }
            String key = etDeviceKey.getText().toString();
            postView("\n设备密钥鉴权(0x9): " + key);
            LmAPILite.SET_DEVICE_KEY_AUTH(key, new IDeviceKeyAuthListenerLite() {
                @Override
                public void onDeviceKeyAuthResult(boolean success, String key) {
                    postView("\n设备密钥鉴权结果: " + (success ? "成功，回传密钥:" + key : "失败"));
                }

                @Override
                public void onAuthStatusResult(boolean authorized) {
                    // 鉴权操作不会触发此回调
                }
            });
        }

        // ==================== 查授权状态（Subcmd=0xA）====================
        if (id == R.id.bt_get_auth_status) {
            postView("\n查授权状态(0xA)");
            LmAPILite.GET_AUTH_STATUS(new IDeviceKeyAuthListenerLite() {
                @Override
                public void onDeviceKeyAuthResult(boolean success, String key) {
                    // 查询操作不会触发此回调
                }

                @Override
                public void onAuthStatusResult(boolean authorized) {
                    postView("\n授权状态: " + (authorized ? "已授权" : "未授权"));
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
```

> 注：`postView()` 为日志打印到界面的辅助方法（与 demo 其他测试页面一致），移植时可替换为自己的日志展示逻辑。

#### 2. activity_device_key_auth.xml（新增文件全文）

```xml
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="15dp"
    tools:context=".activity.DeviceKeyAuthActivity">

    <!-- 标题 -->
    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="设备密钥鉴权（0x81）"
        android:textSize="16sp"
        android:textStyle="bold"/>

    <!-- 设备密钥输入（0x81/0x9）-辉扬 -->
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="15dp"
        android:orientation="horizontal">
        <TextView
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:text="设备密钥:"
            android:textSize="12sp"/>
        <EditText
            android:id="@+id/et_device_key"
            android:layout_width="0dp"
            android:layout_weight="1"
            android:layout_height="wrap_content"
            android:hint="输入设备密钥"
            android:textSize="12sp"/>
    </LinearLayout>

    <!-- 密钥鉴权/查授权状态（0x81/0x9、0xA）-辉扬 -->
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="30dp"
        android:layout_marginTop="5dp"
        android:orientation="horizontal">
        <Button
            android:id="@+id/bt_set_device_key"
            android:layout_width="0dp"
            android:layout_weight="1"
            android:layout_height="wrap_content"
            android:text="密钥鉴权(0x9)"
            android:textSize="12sp"
            android:textColor="@color/white"
            android:background="@drawable/button_bg_state"/>
        <Button
            android:id="@+id/bt_get_auth_status"
            android:layout_width="0dp"
            android:layout_weight="1"
            android:layout_height="wrap_content"
            android:text="查授权状态(0xA)"
            android:textSize="12sp"
            android:textColor="@color/white"
            android:background="@drawable/button_bg_state"/>
    </LinearLayout>

    <!-- 数据显示区（固定高度，避免被挤压） -->
    <TextView
        android:id="@+id/tv_result"
        android:layout_width="match_parent"
        android:layout_height="300dp"
        android:layout_marginTop="15dp"
        android:background="#f0f0f0"
        android:gravity="top"
        android:padding="5dp"
        android:scrollbars="vertical"
        android:textSize="12sp"
        android:text="等待操作..."/>

</LinearLayout>
```

#### 3. TestActivity 入口

**onCreate 按钮注册**（`bt_touch_setting` 注册之后）：

```java
        findViewById(R.id.bt_device_key_auth).setOnClickListener(this);
```

**onClick 跳转**（`bt_touch_setting` 分支之后）：

```java
        if(view.getId()==R.id.bt_device_key_auth) {
            Intent intent=new Intent(this,DeviceKeyAuthActivity.class);
            startActivity(intent);
        }
```

**activity_test.xml 入口按钮**（`bt_touch_setting` 按钮之后）：

```xml
            <Button
                android:id="@+id/bt_device_key_auth"
                android:layout_width="0dp"
                android:layout_weight="1"
                android:layout_height="wrap_content"
                android:text="密钥鉴权(0x81)"
                android:textSize="14sp"
                android:textColor="@color/white"
                android:background="@drawable/button_bg_state"/>
```

#### 4. AndroidManifest.xml 注册

```xml
        <activity
            android:name=".activity.DeviceKeyAuthActivity"
            android:configChanges="orientation|keyboardHidden"
            android:exported="true"
            android:windowSoftInputMode="stateHidden|stateUnchanged"
            android:screenOrientation="user">

        </activity>
```

### 1.5 移植步骤

1. **SDK 层**：按"1.1 SDK 依赖清单"同步 `IDeviceKeyAuthListenerLite.java`（新增）和 `LmAPILite.java`（4处修改），重新编译 blelibrary 并替换项目中的 SDK 依赖（aar 或模块依赖）。
2. **调用层**：按"1.2 SDK 调用示例"直接调用 `LmAPILite.SET_DEVICE_KEY_AUTH()` / `LmAPILite.GET_AUTH_STATUS()`，实现 `IDeviceKeyAuthListenerLite` 回调处理结果即可，无需 UI。
3. **（可选）测试页面**：若需要可视化测试，按"1.4 demo 修改详情"复制 DeviceKeyAuthActivity、布局文件，并完成 AndroidManifest 注册及 TestActivity 入口配置。

> 后续协议批次（aivela、skg 等定制协议）的 demo 修改，将在本文档追加"二、xxx"、"三、xxx"等章节，并同步登记到头部"修改记录（全局）"。

---

## 二、光之萤火协议（0x83 幸运数字 / 0x36 时间戳累计计数次数）

> 2026-12-03 新增，master 分支 LinearMotorActivity（0x83 测试页）承接。

### 2.1 SDK 依赖清单（其他项目需同步的 SDK 修改）

#### 1. 新增文件

**`blelibrary/src/main/java/com/lm/sdk/lmApiInter/ILuckyNumberListenerLite.java`**（全文）：

```java
package com.lm.sdk.lmApiInter;

/**
 * 线性马达幸运数字监听器（光之萤火，cmd=0x83）
 * Subcmd=0x10设置 / 0x11读取，21×uint16（7天×每天3个）
 */
public interface ILuckyNumberListenerLite {
    /**
     * 设置幸运数字结果
     * @param success true-成功（返回0），false-失败
     */
    void onSetLuckyNumberResult(boolean success);

    /**
     * 读取幸运数字结果
     * @param luckyNumbers 幸运数字数组（uint16，按实际返回个数解析，协议固定21个）
     */
    void onGetLuckyNumberResult(int[] luckyNumbers);
}
```

**`blelibrary/src/main/java/com/lm/sdk/lmApiInter/ILinearMotorCountdownListenerLite.java`**（全文，2026-12-30 新增）：

```java
package com.lm.sdk.lmApiInter;

/**
 * 线性马达倒计时震动序列监听器（光之萤火，cmd=0x83）
 * Subcmd=0x12设置 / 0x13读取 / 0x14测试播放
 */
public interface ILinearMotorCountdownListenerLite {
    /**
     * 设置倒计时震动序列结果
     * @param success true-成功（返回0，已写入KV；time>0已启动倒计时 / time=0已开始播放），false-失败
     */
    void onSetCountdownResult(boolean success);

    /**
     * 读取倒计时震动序列结果
     * @param time 倒计时时长，单位10min（与0x12写入值一致；倒计时进行中不回剩余时间）；-1表示无数据（步骤数n=0时仅回步骤数）
     * @param steps 步骤编码数组，每元素为原始编码字节值0~255（bit4-0=震动配置索引，bit7-5=该步骤完成后延时，单位500ms），按实际返回个数解析
     */
    void onGetCountdownResult(int time, int[] steps);

    /**
     * 测试播放倒计时震动序列结果
     * @param success true-成功（返回0，已按KV中序列立即开始播放，抢占当前震动），false-失败（如n=0或索引非法）
     */
    void onTestPlayResult(boolean success);
}
```

**`blelibrary/src/main/java/com/lm/sdk/lmApiInter/ITimestampCountListenerLite.java`**（全文）：

```java
package com.lm.sdk.lmApiInter;

/**
 * 获取时间戳累计计数次数监听器（光之萤火定制，cmd=0x36, subcmd=0x31）
 */
public interface ITimestampCountListenerLite {
    /**
     * 获取时间戳累计计数次数结果
     * @param count 数据套数n（按实际可解析套数回调）
     * @param timestamps 各套时间戳（秒级uint32）
     * @param counts 各套累计计数次数（uint16）
     */
    void onGetTimestampCountResult(int count, long[] timestamps, int[] counts);
}
```

#### 2. 修改文件：`blelibrary/src/main/java/com/lm/sdk/LmAPILite.java`

**a. import 区新增**（`ILinearMotorCountListenerLite` import 之后）：

```java
import com.lm.sdk.lmApiInter.ILuckyNumberListenerLite;
import com.lm.sdk.lmApiInter.ITimestampCountListenerLite;
```

**b. 监听器字段区新增**（`iLinearMotorCountListenerLite` 字段之后）：

```java
    /** 幸运数字监听器（cmd=0x83, Subcmd=0x10设置/0x11读取）-光之萤火使用 */
    private static ILuckyNumberListenerLite iLuckyNumberListenerLite;
    /** 时间戳累计计数次数监听器（cmd=0x36, subcmd=0x31）-光之萤火定制 */
    private static ITimestampCountListenerLite iTimestampCountListenerLite;
```

**c. 响应路由①**：`case LINEAR_MOTOR:`（0x83）分支内，`Subcmd=0x0F`（读取最小计数间隔）解析块之后、`break;` 之前新增两个独立 if：

```java
                    // Subcmd=0x10：设置21个幸运数字结果-光之萤火使用
                    if (data[3] == (byte) 0x10) {
                        if (iLuckyNumberListenerLite != null) {
                            boolean success = data[4] == 0; // 0成功，1失败
                            iLuckyNumberListenerLite.onSetLuckyNumberResult(success);
                        }
                    }
                    // Subcmd=0x11：读取21个幸运数字结果，Data=42字节=21×uint16小端（7天×每天3个），按实际长度解析
                    if (data[3] == (byte) 0x11) {
                        if (iLuckyNumberListenerLite != null) {
                            int count = (data.length - 4) / 2;
                            int[] luckyNumbers = new int[count];
                            for (int i = 0; i < count; i++) {
                                luckyNumbers[i] = (data[4 + i * 2] & 0xFF) | ((data[5 + i * 2] & 0xFF) << 8); // uint16 小端
                            }
                            iLuckyNumberListenerLite.onGetLuckyNumberResult(luckyNumbers);
                        }
                    }
```

**d. 响应路由②**：`case CMD_GET_UN_HISTORY:`（0x36）分支内，`Subcmd=0x2D`（写入历史数据）解析块之后、`break;` 之前新增独立 if（不并入 else-if 链）：

```java
                    // Subcmd=0x31：获取时间戳累计计数次数结果（光之萤火定制），Data=1+6n：[0]套数n，每套=秒级时间戳uint32小端+计数次数uint16小端
                    if (data[3] == (byte) 0x31) {
                        if (iTimestampCountListenerLite != null && data.length > 4) {
                            handleTimestampCount(data);
                        }
                    }
```

**e. 方法区新增**（`CLEAR_LINEAR_MOTOR_COUNT()` 方法之后）：

```java
    /**
     * 设置21个幸运数字（光之萤火使用）
     * Cmd: 0x83, Subcmd: 0x10
     * Data: n×2字节 uint16小端（协议固定21个：7天×每天3个）
     * 返回Data: 1字节 0-成功，1-失败
     *
     * @param luckyNumbers 幸运数字数组（协议为21个）
     * @param listenerLite 回调监听器
     */
    public static void SET_LUCKY_NUMBERS(int[] luckyNumbers, ILuckyNumberListenerLite listenerLite) {
        iLuckyNumberListenerLite = listenerLite;
        int n = luckyNumbers == null ? 0 : luckyNumbers.length;
        ByteBuffer buffer = ByteBuffer.allocate(1 + 2 * n); // 1字节Subcmd + n×2字节uint16
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        buffer.put((byte) 0x10); // Subcmd=0x10
        for (int i = 0; i < n; i++) {
            buffer.putShort((short) luckyNumbers[i]);
        }
        SEND_CMD(convertToBytes(0x83, buffer.array()));
    }

    /**
     * 读取21个幸运数字（光之萤火使用）
     * Cmd: 0x83, Subcmd: 0x11, Data: 空
     * 返回Data: 42字节=21×uint16小端（7天×每天3个），按实际长度解析
     *
     * @param listenerLite 回调监听器
     */
    public static void GET_LUCKY_NUMBERS(ILuckyNumberListenerLite listenerLite) {
        iLuckyNumberListenerLite = listenerLite;
        SEND_CMD(convertToBytes(0x83, new byte[]{0x11}));
    }

    /**
     * 设置倒计时震动序列（光之萤火使用）
     * Cmd: 0x83, Subcmd: 0x12
     * Data: 1(n=0)或2+n字节：[0]步骤数n(0~20，0=清空/关闭倒计时，不带后续字节)，
     *       [1]time倒计时时长(单位10min：1=10分钟后触发；0=设置成功后立即触发；0xFF非法)，
     *       [2..1+n]步骤编码(bit4-0=震动配置索引1~20非0；bit7-5=该步骤完成后延时单位500ms取值1~7即0.5~3.5s，最后一步bit7-5必须为0)
     * 固件校验：包长匹配；索引越界/0、中间步延时为0、最后步延时非0、time=0xFF → 失败不改配置（SDK不做校验直接透传）
     * 返回Data: 1字节 [0] 0-成功（已写入KV；time>0已启动倒计时 / time=0已开始播放），1-失败
     *
     * @param time         倒计时时长，单位10min（n=0清空时无意义，可不传后续字节）
     * @param steps        步骤编码数组（每元素为原始编码值：bit4-0索引、bit7-5延时；null或空=清空/关闭倒计时）
     * @param listenerLite 回调监听器
     */
    public static void SET_LINEAR_MOTOR_COUNTDOWN(int time, int[] steps, ILinearMotorCountdownListenerLite listenerLite) {
        iLinearMotorCountdownListenerLite = listenerLite;
        int n = steps == null ? 0 : steps.length;
        ByteBuffer buffer = ByteBuffer.allocate(2 + n); // 1字节Subcmd + 1字节n + n字节步骤（n>0时再+1字节time，见下）
        if (n == 0) {
            buffer.put((byte) 0x12); // Subcmd=0x12
            buffer.put((byte) 0x00); // n=0：清空/关闭倒计时
        } else {
            buffer = ByteBuffer.allocate(3 + n); // 1字节Subcmd + 1字节n + 1字节time + n字节步骤
            buffer.put((byte) 0x12); // Subcmd=0x12
            buffer.put((byte) n); // 步骤数
            buffer.put((byte) time); // 倒计时时长（单位10min）
            for (int i = 0; i < n; i++) {
                buffer.put((byte) (steps[i] & 0xFF)); // 步骤编码原样透传
            }
        }
        SEND_CMD(convertToBytes(0x83, buffer.array()));
    }

    /**
     * 读取倒计时震动序列（光之萤火使用）
     * Cmd: 0x83, Subcmd: 0x13, Data: 空
     * 返回Data: 1(n=0)或2+n字节：[0]当前KV步骤数n(0~20，n=0时仅回本字节)，[1]time(单位10min，与写入值一致；
     * 倒计时进行中不回剩余时间)，[2..1+n]步骤编码（编码同0x12，最后一步bit7-5=0）
     *
     * @param listenerLite 回调监听器
     */
    public static void GET_LINEAR_MOTOR_COUNTDOWN(ILinearMotorCountdownListenerLite listenerLite) {
        iLinearMotorCountdownListenerLite = listenerLite;
        SEND_CMD(convertToBytes(0x83, new byte[]{0x13}));
    }

    /**
     * 测试播放倒计时震动序列（光之萤火使用）
     * Cmd: 0x83, Subcmd: 0x14, Data: 空
     * 返回Data: 1字节 [0] 0-已按KV中序列立即开始播放（抢占当前震动；KV不修改、播放完不清空），1-失败（如n=0或索引非法）
     *
     * @param listenerLite 回调监听器
     */
    public static void TEST_LINEAR_MOTOR_COUNTDOWN(ILinearMotorCountdownListenerLite listenerLite) {
        iLinearMotorCountdownListenerLite = listenerLite;
        SEND_CMD(convertToBytes(0x83, new byte[]{0x14}));
    }

    /**
     * 获取时间戳累计计数次数（光之萤火定制）
     * Cmd: 0x36, Subcmd: 0x31, Data: 空
     * 返回Data: 1+6n：[0]套数n，每套=秒级时间戳uint32小端+累计计数次数uint16小端
     *
     * @param listenerLite 回调监听器
     */
    public static void GET_TIMESTAMP_COUNT(ITimestampCountListenerLite listenerLite) {
        iTimestampCountListenerLite = listenerLite;
        SEND_CMD(convertToBytes(0x36, new byte[]{0x31}));
    }

    /**
     * 解析时间戳累计计数次数响应（cmd=0x36, subcmd=0x31），Data=1+6n，越界时按实际长度截断
     */
    private static void handleTimestampCount(byte[] data) {
        int n = data[4] & 0xFF;
        int actual = Math.min(n, (data.length - 5) / 6);
        long[] timestamps = new long[actual];
        int[] counts = new int[actual];
        for (int i = 0; i < actual; i++) {
            int base = 5 + i * 6;
            timestamps[i] = (data[base] & 0xFFL)
                    | ((data[base + 1] & 0xFFL) << 8)
                    | ((data[base + 2] & 0xFFL) << 16)
                    | ((data[base + 3] & 0xFFL) << 24); // 秒级uint32小端
            counts[i] = (data[base + 4] & 0xFF) | ((data[base + 5] & 0xFF) << 8); // uint16小端
        }
        iTimestampCountListenerLite.onGetTimestampCountResult(actual, timestamps, counts);
    }
```

### 2.2 SDK 调用示例（其他项目直接使用）

```java
// 设置21个幸运数字（0x83/0x10）
LmAPILite.SET_LUCKY_NUMBERS(luckyNumbers, new ILuckyNumberListenerLite() {
    @Override
    public void onSetLuckyNumberResult(boolean success) {
        // success: true-成功，false-失败
    }

    @Override
    public void onGetLuckyNumberResult(int[] luckyNumbers) {
        // 设置操作不会触发此回调
    }
});

// 读取21个幸运数字（0x83/0x11）
LmAPILite.GET_LUCKY_NUMBERS(new ILuckyNumberListenerLite() {
    @Override
    public void onSetLuckyNumberResult(boolean success) {
        // 读取操作不会触发此回调
    }

    @Override
    public void onGetLuckyNumberResult(int[] luckyNumbers) {
        // luckyNumbers: 21个幸运数字（uint16）
    }
});

// 获取时间戳累计计数次数（0x36/0x31）
LmAPILite.GET_TIMESTAMP_COUNT(new ITimestampCountListenerLite() {
    @Override
    public void onGetTimestampCountResult(int count, long[] timestamps, int[] counts) {
        // count套数据，timestamps[i]为秒级时间戳，counts[i]为累计计数次数
    }
});

// 设置倒计时震动序列（0x83/0x12）：3步（索引3延时1s、索引5延时0.5s、索引7无延时），1小时后触发
// 步骤编码 = (延时bit7-5 << 5) | 索引bit4-0：(1<<5)|3=0x23, (0<<5)|5=0x05, 0x07
LmAPILite.SET_LINEAR_MOTOR_COUNTDOWN(6, new int[]{0x23, 0x05, 0x07}, new ILinearMotorCountdownListenerLite() {
    @Override
    public void onSetCountdownResult(boolean success) {
        // true-成功（已写入KV；time>0已启动倒计时 / time=0已开始播放）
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
// 清空/关闭倒计时：SET_LINEAR_MOTOR_COUNTDOWN(0, null, listener) → Data 仅 n=0

// 读取倒计时震动序列（0x83/0x13）
LmAPILite.GET_LINEAR_MOTOR_COUNTDOWN(new ILinearMotorCountdownListenerLite() {
    @Override
    public void onSetCountdownResult(boolean success) {
        // 读取操作不会触发此回调
    }

    @Override
    public void onGetCountdownResult(int time, int[] steps) {
        // time：单位10min，-1表示无数据（n=0）；steps：步骤编码数组（bit4-0=索引，bit7-5=延时×500ms）
    }

    @Override
    public void onTestPlayResult(boolean success) {
        // 读取操作不会触发此回调
    }
});

// 测试播放倒计时震动序列（0x83/0x14）：立即按KV中序列播放（KV不修改、播完不清空）
LmAPILite.TEST_LINEAR_MOTOR_COUNTDOWN(new ILinearMotorCountdownListenerLite() {
    @Override
    public void onSetCountdownResult(boolean success) {
        // 测试播放操作不会触发此回调
    }

    @Override
    public void onGetCountdownResult(int time, int[] steps) {
        // 测试播放操作不会触发此回调
    }

    @Override
    public void onTestPlayResult(boolean success) {
        // true-已立即播放（抢占当前震动）；false-失败（如n=0或索引非法）
    }
});
```

### 2.3 demo 修改清单

| 文件 | 修改点 |
|------|--------|
| `app/src/main/java/com/lomo/demo/activity/LinearMotorActivity.java` | import 区新增 `ILuckyNumberListenerLite`、`ITimestampCountListenerLite`、`ILinearMotorCountdownListenerLite`；字段区新增 `EditText etLuckyNumbers`、`etCountdownTime`、`etCountdownSteps`；`onCreate` 新增 `et_lucky_numbers` 控件绑定 + 3 个按钮 `setOnClickListener`，新增倒计时 2 输入框 + 4 按钮绑定；`onClick` 新增 3 个分支 + 倒计时 4 个分支（见 2.4） |
| `app/src/main/res/layout/activity_linear_motor.xml` | ① `tv_result` 高度 `0dp+weight=1` → **固定 `300dp`**；② 按钮 ScrollView `wrap_content` → **`0dp+weight=1+fillViewport`**（占剩余空间内部滑动，防挤压显示区）；③ 新增幸运数字输入行（`et_lucky_numbers` + `bt_set_lucky_number`）；④ 新增"获取时间戳累计计数次数(0x36/0x31)"按钮行；⑤ 新增倒计时区块（`et_countdown_time`+`bt_set_countdown` 行、`et_countdown_steps`+`bt_clear_countdown` 行、`bt_get_countdown`+`bt_test_play_countdown` 行） |

### 2.4 demo 修改详情

**onClick 新增 3 个分支**（`bt_get_min_count_interval` 分支之后）：

```java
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
    // 输入框：et_countdown_time=倒计时时长（10min单位）；et_countdown_steps=步骤"索引,延时"扁平逗号对（如3,2,5,1,7,0=3步）
    String timeInput = etCountdownTime.getText().toString().trim();
    String stepsInput = etCountdownSteps.getText().toString().trim();
    // 校验time非空、steps偶数个，解析后组编码：steps[i] = ((delay & 0x07) << 5) | (index & 0x1F)
    // 留空steps = 清空/关闭倒计时（n=0）
    // 调用：LmAPILite.SET_LINEAR_MOTOR_COUNTDOWN(time, steps, listener)，回调onSetCountdownResult(success)
    // 完整实现见 LinearMotorActivity bt_set_countdown 分支
}

// ==================== 清空/关闭倒计时（Subcmd=0x12，n=0） ====================
if (id == R.id.bt_clear_countdown) {
    LmAPILite.SET_LINEAR_MOTOR_COUNTDOWN(0, null, listener); // 回调onSetCountdownResult(success)
}

// ==================== 读取倒计时震动序列（Subcmd=0x13） ====================
if (id == R.id.bt_get_countdown) {
    // 调用GET_LINEAR_MOTOR_COUNTDOWN，回调onGetCountdownResult(time, steps)：
    // time<0或steps空 → 显示"未设置/已清空"；否则解码步骤：索引=steps[i]&0x1F，延时=(steps[i]>>5)&0x07再×500ms
}

// ==================== 测试播放倒计时震动序列（Subcmd=0x14） ====================
if (id == R.id.bt_test_play_countdown) {
    // 调用TEST_LINEAR_MOTOR_COUNTDOWN，回调onTestPlayResult(success)：true=已立即播放（KV不修改、播完不清空）
}
```

**布局关键改动**（`activity_linear_motor.xml`）：

```xml
    <!-- 显示区：固定300dp -->
    <TextView
        android:id="@+id/tv_result"
        android:layout_width="match_parent"
        android:layout_height="300dp"
        .../>

    <!-- 按钮区域：占剩余空间，内部滑动，防止挤压显示区 -->
    <ScrollView
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:fillViewport="true">

        <!-- 幸运数字输入行（含逗号，禁止inputType=number） -->
        <LinearLayout ... android:orientation="horizontal" android:gravity="center_vertical">
            <EditText
                android:id="@+id/et_lucky_numbers"
                android:layout_width="0dp"
                android:layout_weight="1"
                ...
                android:inputType="text"/>
            <Button
                android:id="@+id/bt_set_lucky_number"
                android:layout_width="wrap_content"
                .../>
        </LinearLayout>

        <!-- 倒计时震动序列区块（2026-12-30新增）：time输入行 + steps输入行 + 读取/测试播放行 -->
        <LinearLayout ... android:orientation="horizontal" android:gravity="center_vertical">
            <EditText
                android:id="@+id/et_countdown_time"
                android:layout_width="0dp"
                android:layout_weight="1"
                ...
                android:inputType="number"/>
            <Button
                android:id="@+id/bt_set_countdown"
                android:layout_width="wrap_content"
                .../>
        </LinearLayout>
        <LinearLayout ... android:orientation="horizontal" android:gravity="center_vertical">
            <EditText
                android:id="@+id/et_countdown_steps"
                android:layout_width="0dp"
                android:layout_weight="1"
                ...
                android:inputType="text"/>
            <Button
                android:id="@+id/bt_clear_countdown"
                android:layout_width="wrap_content"
                .../>
        </LinearLayout>
        <LinearLayout ... android:orientation="horizontal">
            <Button android:id="@+id/bt_get_countdown" .../>
            <Button android:id="@+id/bt_test_play_countdown" .../>
        </LinearLayout>
```

> 注意：输入框内容含逗号，必须使用默认 `inputType="text"`，禁止 `inputType="number"`（`et_countdown_time` 为纯数字可用 `number`）。

### 2.5 移植步骤

1. **SDK 层**：按"2.1 SDK 依赖清单"同步 3 个监听器接口（新增，含 `ILinearMotorCountdownListenerLite`）和 `LmAPILite.java`（修改），重新编译 blelibrary 并替换项目中的 SDK 依赖。
2. **调用层**：按"2.2 SDK 调用示例"直接调用 `SET_LUCKY_NUMBERS()` / `GET_LUCKY_NUMBERS()` / `GET_TIMESTAMP_COUNT()` / `SET_LINEAR_MOTOR_COUNTDOWN()` / `GET_LINEAR_MOTOR_COUNTDOWN()` / `TEST_LINEAR_MOTOR_COUNTDOWN()` 并实现回调，无需 UI。
3. **（可选）测试页面**：按"2.3/2.4"在现有 0x83 测试页追加输入行、按钮与布局调整（Manifest 已配置 `windowSoftInputMode` 的页面无需额外配置）。

---

## 三、内部复位循环测试页（0x11/0x00 读版本号 + 0xF2/0x09 复位测试）

> **本节为仅 demo 新增功能，SDK（blelibrary）零改动**：两个指令均使用 SDK 已有方法（`LmAPILite.GET_VERSION(true, listener)` / `LmAPILite.RESET_RESTART()`，后者继承自 BaseLmAPi），其他引用 SDK 的项目按需选装本测试页。

### 3.1 功能说明

用于内部自动化验证"戒指复位后 App 能否重新扫描并恢复连接"：

- **开启测试**后自动循环执行（直到点击"停止"）：读软件版本号（0x11/0x00）→ 间隔 200ms 发复位（0xF2/0x09）→ 戒指断连 → 扫描目标戒指 → 搜到即连 → 连接成功自动进入下一轮
- 扫描期间每 30s 无结果打印一条"30s未扫描到"日志并继续扫描；搜到目标戒指立即停止扫描并发起连接
- 连接过程逐状态显示日志（`BLEService.CONNECT_STATE_*` 全部状态值 1~11）
- 页面全部日志同步保存到 `LM/internal_test.txt`（追加写入）
- 使用前提：进入本页前戒指处于**已连接**状态（开启测试时从 SharedPreferences `"address"` 键取目标 MAC，与 TestActivity 断连重连同源）

### 3.2 新增文件

**`app/src/main/java/com/lomo/demo/activity/InternalTestActivity.java`**（全文）：

```java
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
```

**`app/src/main/res/layout/activity_internal_test.xml`**（全文）：

```xml
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/white"
    android:orientation="vertical"
    android:padding="12dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="horizontal">

        <Button
            android:id="@+id/bt_start_reset_test"
            android:layout_width="0dp"
            android:layout_weight="1"
            android:layout_height="wrap_content"
            android:layout_marginEnd="6dp"
            android:text="开启测试"
            android:textSize="14sp"
            android:textColor="@color/white"
            android:background="@drawable/button_bg_state"/>

        <Button
            android:id="@+id/bt_stop_reset_test"
            android:layout_width="0dp"
            android:layout_weight="1"
            android:layout_height="wrap_content"
            android:layout_marginStart="6dp"
            android:text="停止"
            android:textSize="14sp"
            android:textColor="@color/white"
            android:background="@drawable/button_bg_state"/>

    </LinearLayout>

    <TextView
        android:id="@+id/tv_test_round"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:text="轮次：未开始"
        android:textSize="14sp"
        android:textColor="#000000"/>

    <TextView
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:text="测试日志（同步保存到 LM/internal_test.txt）："
        android:textSize="13sp"
        android:textColor="#000000"/>

    <ScrollView
        android:id="@+id/sv_log"
        android:layout_width="match_parent"
        android:layout_height="300dp"
        android:layout_marginTop="6dp"
        android:background="#F5F5F5"
        android:scrollbars="vertical">

        <TextView
            android:id="@+id/tv_test_log"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:padding="6dp"
            android:textSize="12sp"
            android:textColor="#000000"/>

    </ScrollView>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:orientation="horizontal">

        <Button
            android:id="@+id/bt_copy_test_log"
            android:layout_width="0dp"
            android:layout_weight="1"
            android:layout_height="wrap_content"
            android:layout_marginEnd="6dp"
            android:text="复制测试日志"
            android:textSize="14sp"
            android:textColor="@color/white"
            android:background="@drawable/button_bg_state"/>

        <Button
            android:id="@+id/bt_clear_test_log"
            android:layout_width="0dp"
            android:layout_weight="1"
            android:layout_height="wrap_content"
            android:layout_marginStart="6dp"
            android:text="清除测试日志"
            android:textSize="14sp"
            android:textColor="@color/white"
            android:background="@drawable/button_bg_state"/>

    </LinearLayout>

</LinearLayout>
```

### 3.3 修改文件

**a. `app/src/main/AndroidManifest.xml`**（TestActivity 之后新增注册）：

```xml
        <activity
            android:name=".activity.InternalTestActivity"
            android:configChanges="orientation|keyboardHidden"
            android:exported="true"
            android:windowSoftInputMode="stateHidden|stateUnchanged"
            android:screenOrientation="user">

        </activity>
```

**b. `app/src/main/res/layout/activity_test.xml`**（压力冻结延时按钮所在 LinearLayout 之后新增入口按钮）：

```xml
        <Button
            android:id="@+id/bt_internal_reset_test"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_margin="10dp"
            android:text="内部复位循环测试(0x11/0x00+0xF2/0x09)"
            android:textSize="14sp"
            android:textColor="@color/white"
            android:background="@drawable/button_bg_state"/>
```

**c. `app/src/main/java/com/lomo/demo/activity/TestActivity.java`**（2 处）：

```java
// onCreate 中监听注册区（bt_stress_freeze_delay 之后）：
findViewById(R.id.bt_internal_reset_test).setOnClickListener(this);

// onClick 末尾新增分支（与其他跳转按钮写法一致）：
if(view.getId()==R.id.bt_internal_reset_test) {
    Intent intent=new Intent(this,InternalTestActivity.class);
    startActivity(intent);
}
```

**d. `app/src/main/java/com/lomo/demo/activity/TestActivity.java`**（handler 101 自动重连抑制，**移植必做**）：

```java
if (msg.what == 101) {
    // 内部复位循环测试进行中：跳过自动重连，由 InternalTestActivity 负责扫描重连
    if (InternalTestActivity.sTesting) {
        handler.removeMessages(101);
        return false;
    }

    String mac = UtilSharedPreference.getStringValue(TestActivity.this, "address");
    // ...原有逻辑不变
}
```

> 说明：`InternalTestActivity` 与 `TestActivity` 同包，无需 import。`sTesting` 在开启测试时置 true，停止/销毁时置 false——停止测试后 TestActivity 的断连自动重连恢复正常。

### 3.4 移植步骤

1. 复制 `InternalTestActivity.java` 与 `activity_internal_test.xml` 两个新文件（如项目无 `BaseActivity`，把 `extends BaseActivity` 改为 `extends AppCompatActivity` 并自行处理权限）。
2. 按"3.3"修改 AndroidManifest、activity_test.xml、TestActivity（含 **d 项自动重连抑制**，不做的会导致测试页与主页面同时发起连接）。
3. 无 SDK 依赖变更；`GET_VERSION` / `RESET_RESTART` 为 SDK 既有方法，若项目 SDK 版本较旧请先确认这两个方法存在。
4. 日志文件输出到应用内部存储 `LM/internal_test.txt`（`ImageSaverUtil` 追加模式）。

## 四、广播通用扩展字节解析（SDK 1.8.15）

### 4.1 功能说明

广播厂商自定义数据原 8 字节（字节0 充电/绑定/协议版本 bit 位 + 字节1 固定 0xFF + 字节2-7 MAC），佰屹定制固件尾部追加 3 字节：

| 广播索引 | 佰屹定制含义 | BleDeviceInfo 字段 |
|---------|------------|-------------------|
| 8 | 颜色 | `extByte1` |
| 9 | 圈号 | `extByte2` |
| 10 | 充电状态 | `extByte3` |

- **通用字段设计**：SDK 只透传原始值（0~255），**语义不写死**——不同固件对同一字节的定义可能不同，由 App 自行解释
- **默认值 -1**：表示广播中不存在该字节（0 是合法广播值，用 0 会混淆）；老固件 8 字节广播三个字段全为 -1
- **渐进解析**：按实际广播长度解析（`length>8` 取索引8、`>9` 取索引9、`>10` 取索引10），长度不够自动跳过，无越界风险
- **兼容性**：老固件/老 App 行为完全不变；扫描过滤 `isNeedRing` 已**长度参数化**（见 4.2），老签名默认放行 8/9 字节行为不变，定制固件的扩展广播（如佰屹 11 字节）通过长度参数放行
- **链路**：扫描回调 → `LogicalApi.getBleDeviceInfoWhenBleScan(device, rssi, bytes, 长度白名单...)` → `isNeedRing(bytes, validLengths)` 过滤 → `getBleDeviceInfo`（内部调 `BluetoothState.getInfoByByte` 解析并透传）→ App

### 4.2 SDK 修改清单（其他项目需同步的 SDK 修改）

| 文件 | 改动 |
|------|------|
| `blelibrary/src/main/java/com/lm/sdk/mode/BleDeviceInfo.java` | 新增 `extByte1/extByte2/extByte3`（private int，默认 -1）+ getter/setter |
| `blelibrary/src/main/java/com/lm/sdk/utils/BluetoothState.java` | ① `getInfoByByte` 在 `return bean` 前追加渐进解析（既有解析零改动）② `isNeedRing` 新增长度白名单重载（原签名保留并委托，默认 8/9 行为不变） |
| `blelibrary/src/main/java/com/lm/sdk/LogicalApi.java` | ① `getBleDeviceInfo` 的 bean1 拷贝块追加 extByte1/2/3 透传（不加会丢扩展值）② `getBleDeviceInfoWhenBleScan` 新增 `int... validLengths` 重载 |
| `blelibrary/build.gradle` | versionCode 95 / versionName 1.8.15 |

`getInfoByByte` 追加的解析代码：

```java
//通用扩展字节按实际广播长度渐进解析，长度不够自动跳过（老固件8字节时全部为默认-1）
//语义不写死在SDK：原始值透传，含义由固件定义（佰屹定制当前定义：8=颜色、9=圈号、10=充电状态）
if (bytes.length > 8) {
    bean.setExtByte1(bytes[8] & 0xFF);
}
if (bytes.length > 9) {
    bean.setExtByte2(bytes[9] & 0xFF);
}
if (bytes.length > 10) {
    bean.setExtByte3(bytes[10] & 0xFF);
}
```

`isNeedRing` 长度参数化重载（原 `isNeedRing(byte[])` 保留，委托新重载并默认 8/9）：

```java
public static boolean isNeedRing(byte[] scanRecord, int... validLengths) {
    byte[] bytes = ParseLeAdvData.adv_report_parse(ParseLeAdvData.BLE_GAP_AD_TYPE_MANUFACTURER_SPECIFIC_DATA, scanRecord);
    if (bytes == null || bytes.length < 2) {
        return false;
    }
    String hexString = ConvertUtils.bytes2HexString(bytes);
    if (!"FF".equals(hexString.substring(2, 4))) {
        return false;
    }
    for (int len : validLengths) {
        if (bytes.length == len) {
            return true;
        }
    }
    return false;
}
```

### 4.3 demo 修改清单

| 文件 | 改动 |
|------|------|
| `app/.../adapter/DeviceBean.java` | 新增同名 3 字段（默认 -1）+ getter/setter + toString 追加；**writeToParcel/构造读取不动**（与既有扩展字段一致，不参与 Parcel） |
| `app/.../activity/MainActivity.java` | 扫描回调 deviceBean.setXXX 区块追加 3 行拷贝 |

```java
// MainActivity 扫描回调（deviceBean.setSystemBind 之后）
//通用扩展字节透传（佰屹定制当前定义：1=颜色、2=圈号、3=充电状态，老固件为默认-1）
deviceBean.setExtByte1(bleDeviceInfo.getExtByte1());
deviceBean.setExtByte2(bleDeviceInfo.getExtByte2());
deviceBean.setExtByte3(bleDeviceInfo.getExtByte3());
```

### 4.4 App 调用示例

```java
// 老客户/基础固件：不传长度，默认放行 8/9 字节，行为与旧版本一致
BleDeviceInfo info = LogicalApi.getBleDeviceInfoWhenBleScan(device, rssi, scanRecord);

// 佰屹定制固件：只传定制广播长度 11
BleDeviceInfo infoBy = LogicalApi.getBleDeviceInfoWhenBleScan(device, rssi, scanRecord, 11);

// 1.23.x 定制固件（录音时间戳扩展到字节12）：只传 13
BleDeviceInfo info123 = LogicalApi.getBleDeviceInfoWhenBleScan(device, rssi, scanRecord, 13);

if (infoBy != null && infoBy.getExtByte1() != -1) {
    int color = infoBy.getExtByte1();  // 佰屹定制固件：颜色
}
```

**新老固件混用场景**：如果定制用户的 App 需要同时扫描基础固件戒指（8/9 字节）和自家定制固件戒指，把两者的长度一起传入即可，例如佰屹混用：

```java
// 基础 8/9 字节 + 佰屹定制 11 字节，三种广播都能通过过滤
BleDeviceInfo info = LogicalApi.getBleDeviceInfoWhenBleScan(device, rssi, scanRecord, 8, 9, 11);
```

> 注意：混用传参后 `extByte1/2/3` 需按实际广播长度区分含义——8/9 字节广播是基础固件（extByte 全为 -1），11 字节广播才是佰屹定制（颜色/圈号/充电状态），App 侧用 `getExtByte1() != -1` 判断是否为定制固件戒指。

### 4.5 移植步骤

1. 按表 4.2 同步 SDK 三处 Java 改动 + 升版本号（无 native/C 层改动）。
2. 按表 4.3 同步 demo 两处改动。
3. 验证：老固件（8 字节广播）解析结果与旧版本一致、extByte 全为 -1；新固件广播 extByte1 取到颜色值。
4. 编译由程序员手工执行。
