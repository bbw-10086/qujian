package com.pickup.qujian;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.List;

/** 桌面小组件：一眼看到最新一个取件码。 */
public class PickupWidget extends AppWidgetProvider {

    public static void update(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            ComponentName cn = new ComponentName(c, PickupWidget.class);
            int[] ids = m.getAppWidgetIds(cn);
            if (ids == null || ids.length == 0) return;
            RemoteViews rv = build(c);
            for (int id : ids) m.updateAppWidget(id, rv);
        } catch (Throwable ignored) {
        }
    }

    private static RemoteViews build(Context c) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
        List<JSONObject> pending = Store.pending(c);
        if (pending.isEmpty()) {
            rv.setTextViewText(R.id.w_code, "没有要取的");
            rv.setTextViewText(R.id.w_station, "快递到了会显示在这");
        } else {
            JSONObject o = pending.get(0);
            String code = o.optString("code");
            String station = o.optString("station");
            String when = Times.shortStamp(o.optLong("time", 0));
            String line = station.length() > 0 ? station : "点开看详情";
            if (when.length() > 0) line = line + " · " + when;
            rv.setTextViewText(R.id.w_code, code.length() > 0 ? code : "看短信");
            rv.setTextViewText(R.id.w_station, line);
        }

        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        rv.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 10, i, flags));
        return rv;
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        RemoteViews rv = build(c);
        for (int id : ids) m.updateAppWidget(id, rv);
    }
}
