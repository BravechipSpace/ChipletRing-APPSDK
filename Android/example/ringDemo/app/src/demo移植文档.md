# demo移植文档

> 本文档是 **SDK demo 移植总文档**：本项目 `app` 模块（demo）演示了 SDK 全部协议的调用方式，其他引用本项目生成的 SDK（aar）的项目，可按本文档同步实现需要的协议功能。
> 每次协议新增/修改后，对应的 demo 修改会按"协议批次"追加到本文档相应章节，并在文末修改记录中登记。
> 各批次协议详细说明见对应文档（如 [《辉扬定制协议.md》](../blelibrary/src/main/java/com/lm/sdk/辉扬定制协议.md)、《新增协议方法文档.md》、《aivela定制协议.md》等）。

## 修改记录（全局）

| 日期 | 协议批次 | 修改内容 |
|------|---------|---------|
| 2026-11-09 | 辉扬定制（0x81 密钥鉴权） | 新增设备密钥鉴权（0x81/0x9）、查授权状态（0x81/0xA）协议及 `IDeviceKeyAuthListenerLite` 接口；新增 DeviceKeyAuthActivity 测试页面，TestActivity 添加"密钥鉴权(0x81)"入口按钮 |
| 2026-12-03 | 光之萤火（0x83 幸运数字 / 0x36 时间戳计数） | 新增设置/读取21个幸运数字（0x83/0x10、0x83/0x11）与获取时间戳累计计数次数（0x36/0x31）协议，详见"二、光之萤火协议"；`ILuckyNumberListenerLite`、`ITimestampCountListenerLite` 接口；LinearMotorActivity 新增幸运数字输入行+3个测试按钮，显示区固定300dp、按钮区改为可滑动防挤压 |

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
```

### 2.3 demo 修改清单

| 文件 | 修改点 |
|------|--------|
| `app/src/main/java/com/lomo/demo/activity/LinearMotorActivity.java` | import 区新增 `ILuckyNumberListenerLite`、`ITimestampCountListenerLite`；字段区新增 `EditText etLuckyNumbers`；`onCreate` 新增 `et_lucky_numbers` 控件绑定 + 3 个按钮 `setOnClickListener`；`onClick` 新增 3 个分支（见 2.4） |
| `app/src/main/res/layout/activity_linear_motor.xml` | ① `tv_result` 高度 `0dp+weight=1` → **固定 `300dp`**；② 按钮 ScrollView `wrap_content` → **`0dp+weight=1+fillViewport`**（占剩余空间内部滑动，防挤压显示区）；③ 新增幸运数字输入行（`et_lucky_numbers` + `bt_set_lucky_number`）；④ 新增"获取时间戳累计计数次数(0x36/0x31)"按钮行 |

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
```

> 注意：输入框内容含逗号，必须使用默认 `inputType="text"`，禁止 `inputType="number"`。

### 2.5 移植步骤

1. **SDK 层**：按"2.1 SDK 依赖清单"同步 2 个监听器接口（新增）和 `LmAPILite.java`（5 处修改），重新编译 blelibrary 并替换项目中的 SDK 依赖。
2. **调用层**：按"2.2 SDK 调用示例"直接调用 `SET_LUCKY_NUMBERS()` / `GET_LUCKY_NUMBERS()` / `GET_TIMESTAMP_COUNT()` 并实现回调，无需 UI。
3. **（可选）测试页面**：按"2.3/2.4"在现有 0x83 测试页追加输入行、按钮与布局调整（Manifest 已配置 `windowSoftInputMode` 的页面无需额外配置）。
