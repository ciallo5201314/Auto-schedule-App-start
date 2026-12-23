package com.miao.autoopen;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.view.WindowManager;
import android.widget.Toast;

public class AlarmActivity extends Activity {

    private PowerManager.WakeLock wl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        android.util.Log.i("AutoOpen", "AlarmActivity shown, pkg=" + getIntent().getStringExtra("pkg"));

        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "miao:autoopen");
        wl.acquire(30000L);

        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km.isKeyguardLocked()) {
            // 无密码锁直接解除；有密码/图案锁会弹出解锁界面，解锁后即看到目标应用
            km.requestDismissKeyguard(this, null);
        }

        String pkg = getIntent().getStringExtra("pkg");
        openTarget(pkg);
        Scheduler.rebuild(this); // 重排全部任务（本次任务顺延到明天）

        new Handler(getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                finish();
            }
        }, 800);
    }

    private void openTarget(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            Toast.makeText(this, "任务数据缺失", Toast.LENGTH_LONG).show();
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) {
            Toast.makeText(this, "未找到目标应用：" + pkg, Toast.LENGTH_LONG).show();
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(launch);
        } catch (Exception e) {
            Notifier.showFullScreen(this, pkg);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Overlay.hide();
        if (wl != null && wl.isHeld()) wl.release();
    }
}