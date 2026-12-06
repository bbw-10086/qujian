package com.pickup.qujian;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 通知栏上的「已经取走了」。 */
public class DoneReceiver extends BroadcastReceiver {

    public static final String ACTION_DONE = "com.pickup.qujian.ACTION_DONE";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        if (ACTION_DONE.equals(intent.getAction())) {
            String id = intent.getStringExtra("id");
            if (id != null) Store.markDone(context, id);
            Notifier.refresh(context);
            PickupWidget.update(context);
        }
    }
}
