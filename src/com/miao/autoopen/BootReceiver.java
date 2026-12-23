package com.miao.autoopen;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        // 开机/改时间/改时区后重建全部任务闹钟，并拉起保活服务
        Scheduler.rebuild(context);
        GuardService.start(context);
    }
}