package com.miao.autoopen;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private LinearLayout container;
    private TextView tvEmpty;

    private final List<String> appPkgs = new ArrayList<>();
    private final List<String> appLabels = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        container = (LinearLayout) findViewById(R.id.task_container);
        tvEmpty = (TextView) findViewById(R.id.tv_empty);
        loadApps();

        findViewById(R.id.btn_add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddDialog();
            }
        });

        findViewById(R.id.btn_battery).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName()));
                try {
                    startActivity(i);
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
            }
        });

        findViewById(R.id.btn_permission).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // vivo：应用权限详情（悬浮窗/后台弹出界面/通知等）
                try {
                    Intent i = new Intent("com.vivo.permissionmanager.devicestate.action.MANAGE_APP_PERMISSIONS");
                    i.putExtra("android.intent.extra.PACKAGE_NAME", getPackageName());
                    startActivity(i);
                    return;
                } catch (Exception ignored) {
                }
                fallbackToAppDetails();
            }
        });

        findViewById(R.id.btn_autostart).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 优先直达 vivo「耗电管理/后台耗电管理」页
                try {
                    Intent i = new Intent();
                    i.setComponent(new android.content.ComponentName(
                            "com.iqoo.powersaving",
                            "com.iqoo.powersaving.PowerManagerSettingsActivity"));
                    startActivity(i);
                    return;
                } catch (Exception ignored) {
                }
                // 回退：vivo 权限管理总页（自启动等）；其他品牌回退应用详情
                try {
                    startActivity(new Intent("com.iqoo.secure.PERMISSION_MANAGER"));
                    return;
                } catch (Exception ignored) {
                }
                fallbackToAppDetails();
            }
        });

        // 打开应用时自动补排所有任务，防止后台被清后闹钟丢失
        Scheduler.rebuild(this);
        GuardService.start(this);
        renderTasks();
        requestNotif();
        refreshPermStatus();
    }

    private void refreshPermStatus() {
        try {
            TextView tv = (TextView) findViewById(R.id.tv_perm_status);
            if (tv == null) return;
            StringBuilder sb = new StringBuilder("权限状态：");
            sb.append("悬浮窗 ").append(Settings.canDrawOverlays(this) ? "✅" : "❌");
            sb.append(" · 电池优化 ");
            if (Build.VERSION.SDK_INT >= 23) {
                sb.append(getSystemService(android.os.PowerManager.class)
                        .isIgnoringBatteryOptimizations(getPackageName()) ? "✅" : "❌");
            }
            sb.append(" · 通知 ");
            if (Build.VERSION.SDK_INT >= 33) {
                sb.append(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED ? "✅" : "❌");
            }
            String label = "（❌=点下方按钮去开启）";
            if (sb.indexOf("❌") >= 0) {
                tv.setText(sb + " " + label);
                tv.setTextColor(0xFFB00020);
            } else {
                tv.setText(sb.toString() + " 全开，OK！");
                tv.setTextColor(0xFF1B7F3B);
            }
        } catch (Exception ignored) {
        }
    }

    private void fallbackToAppDetails() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            Toast.makeText(MainActivity.this, "无法打开设置页", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadApps() {
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = getPackageManager().queryIntentActivities(main, 0);
        appPkgs.clear();
        appLabels.clear();
        for (ResolveInfo ri : list) {
            String pkg = ri.activityInfo.packageName;
            String label = (String) getPackageManager().getApplicationLabel(ri.activityInfo.applicationInfo);
            if (label == null || label.isEmpty()) label = pkg;
            appPkgs.add(pkg);
            appLabels.add(label);
        }
    }

    private void showAddDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_add_task, null);
        final EditText et = (EditText) v.findViewById(R.id.et_search);
        final ListView lv = (ListView) v.findViewById(R.id.lv_apps);

        final List<Integer> shownIdx = new ArrayList<>();
        for (int i = 0; i < appPkgs.size(); i++) shownIdx.add(i);

        final ArrayAdapter<String> ad = new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1);
        lv.setAdapter(ad);

        final Runnable doFilter = new Runnable() {
            @Override
            public void run() {
                String q = et.getText().toString().trim().toLowerCase(Locale.ROOT);
                shownIdx.clear();
                for (int i = 0; i < appPkgs.size(); i++) {
                    if (q.isEmpty()
                            || appLabels.get(i).toLowerCase(Locale.ROOT).contains(q)
                            || appPkgs.get(i).toLowerCase(Locale.ROOT).contains(q)) {
                        shownIdx.add(i);
                    }
                }
                ad.clear();
                for (int i : shownIdx) {
                    ad.add(appLabels.get(i));
                }
                ad.notifyDataSetChanged();
            }
        };

        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { doFilter.run(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        doFilter.run();

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("选择要自动打开的应用")
                .setView(v)
                .setNegativeButton("取消", null)
                .create();

        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                int real = shownIdx.get(pos);
                final String pkg = appPkgs.get(real);
                final String label = appLabels.get(real);
                dlg.dismiss();
                showAddTimeDialog(pkg, label);
            }
        });

        dlg.show();
    }

    private void showAddTimeDialog(final String pkg, final String label) {
        View v = getLayoutInflater().inflate(R.layout.dialog_time, null);
        final TimePicker tp = (TimePicker) v.findViewById(R.id.tp_time);
        final EditText etSec = (EditText) v.findViewById(R.id.et_sec);
        tp.setIs24HourView(true);
        Calendar now = Calendar.getInstance();
        now.add(Calendar.MINUTE, 1); // 默认当前+1分钟，减少等待
        tp.setHour(now.get(Calendar.HOUR_OF_DAY));
        tp.setMinute(now.get(Calendar.MINUTE));
        etSec.setText("0");
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("选择时间（每天重复）")
                .setView(v)
                .setPositiveButton("确定", null)
                .setNegativeButton("取消", null)
                .create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface di) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        int h = tp.getHour(), m = tp.getMinute();
                        int s = 0;
                        try {
                            s = Integer.parseInt(etSec.getText().toString().trim());
                        } catch (Exception e) {
                        }
                        if (s < 0 || s > 59) s = 0;
                        addTask(pkg, label, h, m, s);
                        d.dismiss();
                    }
                });
            }
        });
        d.show();
    }

    private void addTask(String pkg, String label, int hour, int minute, int sec) {
        Prefs p = Prefs.get(this);
        JSONArray tasks = p.getTasks();
        tasks.put(Prefs.newTask(System.currentTimeMillis(), pkg, label, hour, minute, sec, true));
        p.saveTasks(tasks);
        Scheduler.rebuild(this);
        renderTasks();
        requestNotif();
        Toast.makeText(this, "已添加：每天 " + Scheduler.fmt(hour, minute, sec) + " 打开 " + label, Toast.LENGTH_LONG).show();
    }

    private void showEditTimeDialog(final JSONObject o, final JSONArray tasks) {
        View v = getLayoutInflater().inflate(R.layout.dialog_time, null);
        final TimePicker tp = (TimePicker) v.findViewById(R.id.tp_time);
        final EditText etSec = (EditText) v.findViewById(R.id.et_sec);
        tp.setIs24HourView(true);
        tp.setHour(o.optInt("hour", 9));
        tp.setMinute(o.optInt("minute", 0));
        etSec.setText(String.valueOf(o.optInt("sec", 0)));
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("修改触发时间（每天重复）")
                .setView(v)
                .setPositiveButton("确定", null)
                .setNegativeButton("取消", null)
                .create();
        d.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface di) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        int h = tp.getHour(), m = tp.getMinute();
                        int s = 0;
                        try {
                            s = Integer.parseInt(etSec.getText().toString().trim());
                        } catch (Exception e) {
                        }
                        if (s < 0 || s > 59) s = 0;
                        try {
                            o.put("hour", h);
                            o.put("minute", m);
                            o.put("sec", s);
                        } catch (Exception e) {
                        }
                        Prefs.get(MainActivity.this).saveTasks(tasks);
                        Scheduler.rebuild(MainActivity.this);
                        renderTasks();
                        d.dismiss();
                    }
                });
            }
        });
        d.show();
    }

    private void renderTasks() {
        container.removeAllViews();
        final Prefs p = Prefs.get(this);
        JSONArray tasks = p.getTasks();
        tvEmpty.setVisibility(tasks.length() == 0 ? View.VISIBLE : View.GONE);

        LayoutInflater inf = getLayoutInflater();
        for (int i = 0; i < tasks.length(); i++) {
            final JSONObject o = tasks.optJSONObject(i);
            if (o == null) continue;
            View row = inf.inflate(R.layout.item_task, container, false);
            final Switch sw = (Switch) row.findViewById(R.id.sw_task);
            final TextView tvLabel = (TextView) row.findViewById(R.id.tv_label);
            final TextView tvSub = (TextView) row.findViewById(R.id.tv_sub);

            sw.setChecked(o.optBoolean("enabled", true));
            tvLabel.setText(o.optString("label", o.optString("pkg", "?")));
            tvSub.setText("每天 " + Scheduler.fmt(o.optInt("hour", 9), o.optInt("minute", 0), o.optInt("sec", 0))
                    + " · " + o.optString("pkg", ""));

            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton v, boolean checked) {
                    try { o.put("enabled", checked); } catch (Exception e) { }
                    p.saveTasks(tasks);
                    Scheduler.rebuild(MainActivity.this);
                }
            });

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEditTimeDialog(o, tasks);
                }
            });

            row.findViewById(R.id.btn_del).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    long id = o.optLong("id", 0);
                    JSONArray old = Prefs.get(MainActivity.this).getTasks();
                    JSONArray next = new JSONArray();
                    for (int k = 0; k < old.length(); k++) {
                        JSONObject x = old.optJSONObject(k);
                        if (x != null && x.optLong("id", 0) != id) next.put(x);
                    }
                    Prefs.get(MainActivity.this).saveTasks(next);
                    Scheduler.rebuild(MainActivity.this);
                    renderTasks();
                    Toast.makeText(MainActivity.this, "任务已删除", Toast.LENGTH_SHORT).show();
                }
            });

            container.addView(row);
        }
    }

    private void requestNotif() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            }
        }
    }
}