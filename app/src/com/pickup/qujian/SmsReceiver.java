package com.pickup.qujian;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.telephony.SmsMessage;

/** 唯一的入口：短信来了，先判断是不是「取件」短信。 */
public class SmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        Bundle bundle = intent.getExtras();
        if (bundle == null) return;

        Object[] pdus = (Object[]) bundle.get("pdus");
        if (pdus == null) return;

        String format = bundle.getString("format");
        StringBuilder sb = new StringBuilder();
        String sender = "";

        for (Object pdu : pdus) {
            SmsMessage msg;
            try {
                if (Build.VERSION.SDK_INT >= 23) {
                    msg = SmsMessage.createFromPdu((byte[]) pdu, format);
                } else {
                    msg = SmsMessage.createFromPdu((byte[]) pdu);
                }
            } catch (Throwable t) {
                msg = null;
            }
            if (msg == null) continue;
            if (sender.length() == 0) {
                String a = msg.getOriginatingAddress();
                if (a != null) sender = a;
            }
            String b = msg.getMessageBody();
            if (b != null) sb.append(b);
        }

        String body = sb.toString();
        if (!PickupParser.isPickup(body)) return;

        String code = PickupParser.parseCode(body);
        String station = PickupParser.parseStation(body);

        String id = Store.add(context, code, station, body, sender);
        Notifier.show(context, id, code, station, body);
        PickupWidget.update(context);

        try {
            Intent open = new Intent(context, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("speakId", id);
            context.startActivity(open);
        } catch (Throwable ignored) {
            // 后台启动被系统拦了也没关系，通知还在
        }
    }
}
