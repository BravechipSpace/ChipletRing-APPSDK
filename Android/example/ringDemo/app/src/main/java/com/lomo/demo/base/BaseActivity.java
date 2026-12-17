package com.lomo.demo.base;


import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.lm.sdk.LmAPI;
import com.lm.sdk.LmAPILite;
import com.lm.sdk.inter.IResponseListener;
import com.lm.sdk.lmApiInter.IResponseListenerLite;
import com.lm.sdk.mode.SystemControlBean;
import com.lomo.demo.R;
import com.lomo.demo.views.ActManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 作者: Sunshine
 * 时间: 2017/11/4.
 * 邮箱: 44493547@qq.com
 * 描述:
 *
 * @author Lizhao
 */

public class BaseActivity extends AppCompatActivity implements IResponseListenerLite {



    private int REQUEST_CODE_PERMISSION = 0x00099;
    private static boolean cmdListenerInit=false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

           // LmAPI.addWLSCmdListener(this, this);
            cmdListenerInit=true;

        ActManager.getAppManager().addActivity(this);
    }

    @Override
    protected void onPostCreate(@Nullable Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        // 标题栏左上角返回键（布局含tv_back时自动绑定；onPostCreate时setContentView已完成）
        View backBtn = findViewById(R.id.tv_back);
        if (backBtn != null) {
            backBtn.setOnClickListener(v -> finish());
        }
    }

    /**
     * 绑定"复制数据区域/清除数据区域"按钮（布局中id固定为bt_copy_data/bt_clear_data），
     * 布局未加这两个按钮时静默跳过
     */
    protected void bindDataAreaButtons(final TextView dataArea) {
        View copyBtn = findViewById(R.id.bt_copy_data);
        if (copyBtn != null) {
            copyBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("data_area", dataArea.getText().toString()));
                    Toast.makeText(BaseActivity.this, "数据区域已复制到剪贴板", Toast.LENGTH_SHORT).show();
                }
            });
        }
        View clearBtn = findViewById(R.id.bt_clear_data);
        if (clearBtn != null) {
            clearBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dataArea.setText("");
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
       // LmAPI.removeWLSCmdListener(this);
        ActManager.getAppManager().finishActivity(this);
    }


    @Override
    protected void onResume() {
        super.onResume();
        LmAPILite.clearWLSCmdListener();
        LmAPILite.addWLSCmdListener(this, this);

    }

    @Override
    protected void onStop() {
        super.onStop();
        LmAPILite.removeWLSCmdListener(this);
    }

    /**
     * 请求权限
     *
     * @param permissions 请求的权限
     * @param requestCode 请求权限的请求码
     */
    public void requestPermission(String[] permissions, int requestCode) {
        this.REQUEST_CODE_PERMISSION = requestCode;
        if (checkPermissions(permissions)) {
            permissionSuccess(REQUEST_CODE_PERMISSION);
        } else {
            List<String> needPermissions = getDeniedPermissions(permissions);
            ActivityCompat.requestPermissions(this, needPermissions.toArray(new String[needPermissions.size()]), REQUEST_CODE_PERMISSION);
        }
    }

    /**
     * 检测所有的权限是否都已授权
     *
     * @param permissions
     * @return
     */
    public boolean checkPermissions(String[] permissions) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true;
        }

        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) !=
                    PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    /**
     * 获取权限集中需要申请权限的列表
     *
     * @param permissions
     * @return
     */
    private List<String> getDeniedPermissions(String[] permissions) {
        List<String> needRequestPermissionList = new ArrayList<>();
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) !=
                    PackageManager.PERMISSION_GRANTED ||
                    ActivityCompat.shouldShowRequestPermissionRationale(this, permission)) {
                needRequestPermissionList.add(permission);
            }
        }
        return needRequestPermissionList;
    }


    /**
     * 系统请求权限回调
     *
     * @param requestCode
     * @param permissions
     * @param grantResults
     */
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_PERMISSION) {
            if (verifyPermissions(grantResults)) {
                permissionSuccess(REQUEST_CODE_PERMISSION);
            } else {
                permissionFail(REQUEST_CODE_PERMISSION);
                showTipsDialog();
            }
        }
    }

    /**
     * 确认所有的权限是否都已授权
     *
     * @param grantResults
     * @return
     */
    private boolean verifyPermissions(int[] grantResults) {
        for (int grantResult : grantResults) {
            if (grantResult != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    /**
     * 显示提示对话框
     */
    private void showTipsDialog() {
       //TODO 提示用户未授权
    }

    /**
     * 启动当前应用设置页面
     */
    private void startAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    /**
     * 获取权限成功
     *
     * @param requestCode
     */
    public void permissionSuccess(int requestCode) {


    }

    /**
     * 权限获取失败
     *
     * @param requestCode
     */
    public void permissionFail(int requestCode) {

    }

    @Override
    public void lmBleConnecting(int code) {

    }

    @Override
    public void lmBleConnectionSucceeded(int code) {

    }

    @Override
    public void lmBleConnectionFailed(int code) {

    }

    @Override
    public void timeOut(String cmd) {

    }

    @Override
    public void saveData(String str_data) {

    }


}
