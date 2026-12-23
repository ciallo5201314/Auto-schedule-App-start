package com.miao.autoopen;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class GuardService extends Service {
    private static final String CH = "guard";
    private static final long CHECK_INTERVAL = 20000L; // 20 秒自检一次
    private static final long FIRE_WINDOW = 25000L;    // 到点后 25 秒窗口内补触发
    private static final long CATCH_UP_GAP = 10 * 60 * 1000L; // 错过补触发的最小间隔(10分钟)

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Long, Long> lastFired = new HashMap<>();

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            ensureFired();
            catchUpMissed();
            handler.postDelayed(this, CHECK_INTERVAL);
        }
    };

    /** 监听亮屏/解锁：错过的时间点，在下次亮屏/解锁时补打开 */
    private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            android.util.Log.i("AutoOpen", "screen event: " + intent.getAction());
            catchUpMissed();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "定时任务保活", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("保持定时任务在后台可靠运行");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle("自动定时打开")
                .setContentText("定时任务运行中，到点自动打开目标应用")
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
        startForeground(2, n);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_SCREEN_ON);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(unlockReceiver, f, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(unlockReceiver, f);
            }
        } catch (Exception e) {
            android.util.Log.w("AutoOpen", "reg receiver fail: " + e);
        }
    }

    @Override
    public void onDestroy() {
        try {
            unregisterReceiver(unlockReceiver);
        } catch (Exception ignored) {
        }
        handler.removeCallbacks(tick);
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    /**
     * 服务内自检：不依赖系统广播，进程活着就一定能到点触发。
     */
    private void ensureFired() {
        long now = System.currentTimeMillis();
        JSONArray tasks = Prefs.get(this).getTasks();
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject o = tasks.optJSONObject(i);
            if (o == null) continue;
            if (!o.optBoolean("enabled", true)) continue;
            String pkg = o.optString("pkg", "");
            long id = o.optLong("id", 0);
            int h = o.optInt("hour", 9);
            int m = o.optInt("minute", 0);
            int s = o.optInt("sec", 0);
            long t = Scheduler.nextTrigger(h, m, s);
            if (t <= now && now - t < FIRE_WINDOW) {
                if (markFired(id, now)) {
                    android.util.Log.i("AutoOpen", "service tick fire, pkg=" + pkg);
                    Trigger.fire(this, pkg);
                }
            }
        }
    }

    /**
     * 错过补触发：任务「今天」的到点时刻已过（当时黑屏/冻结没触发），
     * 在服务自检或亮屏/解锁事件时补打开一次。
     * 用「今天是否已触发过」去重：同一天最多补一次，不会重复打扰。
     */
    private void catchUpMissed() {
        long now = System.currentTimeMillis();
        Prefs prefs = Prefs.get(this);
        JSONObject fired = prefs.getFired();
        JSONArray tasks = prefs.getTasks();
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject o = tasks.optJSONObject(i);
            if (o == null) continue;
            if (!o.optBoolean("enabled", true)) continue;
            String pkg = o.optString("pkg", "");
            long id = o.optLong("id", 0);
            int h = o.optInt("hour", 9);
            int m = o.optInt("minute", 0);
            int s = o.optInt("sec", 0);

            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, h);
            cal.set(Calendar.MINUTE, m);
            cal.set(Calendar.SECOND, s);
            cal.set(Calendar.MILLISECOND, 0);
            long todayT = cal.getTimeInMillis();
            if (todayT > now || now - todayT >= 24L * 3600 * 1000) continue;
            if (firedToday(fired, id, todayT)) continue; // 今天已经触发过/补过
            if (markFired(id, now)) {
                android.util.Log.i("AutoOpen", "catch up fire, pkg=" + pkg
                        + " missedAt=" + todayT);
                Trigger.fire(this, pkg);
            }
        }
    }

    private boolean firedToday(JSONObject fired, long id, long todayT) {
        long f = fired.optLong(String.valueOf(id), 0);
        if (f == 0) return false;
        Calendar c1 = Calendar.getInstance();
        c1.setTimeInMillis(f);
        Calendar c2 = Calendar.getInstance();
        c2.setTimeInMillis(todayT);
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR)
                && c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR);
    }

    /** 返回 true 表示这次应该触发（去重 + 持久化记录） */
    private synchronized boolean markFired(long id, long now) {
        Long last = lastFired.get(id);
        if (last != null && now - last <= CATCH_UP_GAP) return false;
        JSONObject fired = Prefs.get(this).getFired();
        long prev = fired.optLong(String.valueOf(id), 0);
        if (prev != 0 && now - prev <= CATCH_UP_GAP) return false;
        lastFired.put(id, now);
        try {
            fired.put(String.valueOf(id), now);
        } catch (Exception ignored) {
        }
        Prefs.get(this).saveFired(fired);
        return true;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public static void start(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(new Intent(c, GuardService.class));
            } else {
                c.startService(new Intent(c, GuardService.class));
            }
        } catch (Exception ignored) {
        }
    }
}