package com.pickup.qujian;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONObject;

import java.util.List;

/** 一条高优先级通知，锁屏上直接能看到取件码。 */
public final class Notifier {

    public static final int ID = 1001;
    private static final String CHANNEL = "pickup";

    private Notifier() {
    }

    public static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(
                CHANNEL, "快递到了", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("快递到站时提醒取件码");
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
    }

    public static void show(Context c, String id, String code, String station, String body) {
        ensureChannel(c);
        NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;

        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra("speakId", id);
        PendingIntent pi = PendingIntent.getActivity(c, 1, open, flags);

        Intent done = new Intent(c, DoneReceiver.class);
        done.setAction(DoneReceiver.ACTION_DONE);
        done.putExtra("id", id);
        PendingIntent pd = PendingIntent.getBroadcast(c, 2, done, flags);

        int count = Store.pending(c).size();
        String title = count > 1 ? ("有 " + count + " 个快递到了") : "有快递到了";
        String hm = timeOf(c, id);
        String text = (station.length() > 0 ? station + " · " : "")
                + "取件码 " + (code.length() > 0 ? code : "见短信")
                + (hm.length() > 0 ? " · " + hm : "");

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(c, CHANNEL);
        } else {
            b = new Notification.Builder(c);
        }

        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text + "\n\n" + body))
                .setPriority(Notification.PRIORITY_HIGH)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setWhen(System.currentTimeMillis());

        if (Build.VERSION.SDK_INT >= 21) {
            b.setVisibility(Notification.VISIBILITY_PUBLIC);
        }
        if (Build.VERSION.SDK_INT < 26) {
            b.setDefaults(Notification.DEFAULT_ALL);
        }

        b.addAction(R.drawable.ic_stat, "已经取走了", pd);

        try {
            b.setFullScreenIntent(pi, true);
        } catch (Throwable ignored) {
        }

        try {
            nm.notify(ID, b.build());
        } catch (Throwable ignored) {
        }
    }

    /** 取这条记录的时间，显示成「今天 / 三天前 / 一个星期前」。 */
    private static String timeOf(Context c, String id) {
        for (JSONObject o : Store.all(c)) {
            if (id != null && id.equals(o.optString("id"))) {
                return Times.shortStamp(o.optLong("time", 0));
            }
        }
        return "";
    }

    public static void cancel(Context c) {
        NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID);
    }

    /** 取走一件后重算：还有没取的就按最新的重发一条，全取完就撤掉。 */
    public static void refresh(Context c) {
        List<JSONObject> pending = Store.pending(c);
        if (pending.isEmpty()) {
            cancel(c);
            return;
        }
        JSONObject o = pending.get(0);
        show(c, o.optString("id"), o.optString("code"),
                o.optString("station"), o.optString("body"));
    }
}
