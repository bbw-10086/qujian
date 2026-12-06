package com.pickup.qujian;

import android.app.Notification;
import android.content.ComponentName;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * 监听别的 App 的通知：拼多多、抖音、小红书、淘宝、菜鸟、京东…
 * 它们的「取件提醒」通知里同样有取件码，规则和短信一样，所以直接复用 PickupParser。
 * 只处理解析出来像取件的，其余通知不保存、不上传。
 */
public class NotifyListener extends NotificationListenerService {

    /** 购物类 App：来了通知先记一条日志，方便看它们到底发什么。 */
    private static final String[] WATCH = {
            "com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme.lite",
            "com.taobao.taobao", "com.tmall.wireless",
            "com.xunmeng.pinduoduo", "com.xingin.xhs",
            "com.jingdong.app.mall", "com.cainiao.wireless",
            "com.fcbox.hiveconsumer"
    };

    private boolean watched(String pkg) {
        for (String w : WATCH) {
            if (w.equals(pkg)) return true;
        }
        return false;
    }

    /** 短信类 App 的通知跳过：短信已经由广播 + 收件箱扫描处理，避免重复两张卡。 */
    private static final String[] SKIP = {
            "com.android.mms", "com.android.messaging",
            "com.google.android.apps.messaging",
            "com.vivo.mms", "com.huawei.mms", "com.hihonor.mms",
            "com.sec.android.app.messaging", "com.miui.smsextra"
    };

    private boolean skip(String pkg) {
        for (String s : SKIP) {
            if (s.equals(pkg)) return true;
        }
        return false;
    }

    /** 被系统断开时自己接回来（更新安装、省电清理之后常见）。 */
    @Override
    public void onListenerDisconnected() {
        try {
            requestRebind(new ComponentName(this, NotifyListener.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        try {
            String pkg = sbn.getPackageName();
            if (pkg == null || pkg.equals(getPackageName()) || skip(pkg)) return;

            Notification n = sbn.getNotification();
            if (n == null || n.extras == null) return;

            String title = str(n.extras.getCharSequence(Notification.EXTRA_TITLE));
            String text = collect(n.extras);
            if (text.length() == 0) return;

            if (watched(pkg)) {
                android.util.Log.i("PICKUPLOG", pkg + " || " + title + " || " + text);
            }
            if (!PickupParser.isPickup(text)) return;

            // 同一条内容可能既进了短信又弹了通知，只记一次
            if (Store.hasBody(this, text)) return;

            String code = PickupParser.parseCode(text);
            String station = PickupParser.parseStation(text);
            String id = Store.add(this, code, station, text,
                    title.length() > 0 ? title : pkg);
            Notifier.show(this, id, code, station, text);
            PickupWidget.update(this);
        } catch (Throwable ignored) {
        }
    }

    private String collect(Bundle ex) {
        StringBuilder sb = new StringBuilder();
        add(sb, ex.getCharSequence(Notification.EXTRA_TEXT));
        add(sb, ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
        add(sb, ex.getCharSequence(Notification.EXTRA_SUB_TEXT));
        CharSequence[] lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) {
            for (CharSequence c : lines) add(sb, c);
        }
        return sb.toString().trim();
    }

    private String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    private void add(StringBuilder sb, CharSequence cs) {
        if (cs == null) return;
        String s = cs.toString().trim();
        if (s.length() == 0) return;
        if (sb.indexOf(s) >= 0) return;
        if (sb.length() > 0) sb.append(' ');
        sb.append(s);
    }
}
