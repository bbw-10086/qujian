package com.pickup.qujian;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ = 9;

    private static final int INK = 0xFF131519;
    private static final int MUTED = 0xFF6B7280;
    private static final int GREEN = 0xFF0E9F6E;
    private static final int PAPER = 0xFFF6F3EE;

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private LinearLayout list;
    private LinearLayout banner;
    private LinearLayout filterRow;
    private int days = 0;
    private TextView header;
    private TextView subtitle;

    private TextToSpeech tts;
    private boolean ttsReady;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            if (Build.VERSION.SDK_INT >= 21) getWindow().setStatusBarColor(PAPER);
        } catch (Throwable ignored) {
        }

        buildUi();
        Notifier.ensureChannel(this);

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status != TextToSpeech.SUCCESS) return;
                try {
                    int r = tts.setLanguage(Locale.CHINA);
                    ttsReady = r != TextToSpeech.LANG_MISSING_DATA
                            && r != TextToSpeech.LANG_NOT_SUPPORTED;
                } catch (Throwable ignored) {
                }
            }
        });

        askPermissions();
        handleTestIntent(getIntent());
        rebindListenerIfNeeded();
    }

    /** 调试用：只有 debuggable 包里生效，用 adb 灌一条短信原文跑完整流程。 */
    private void handleTestIntent(Intent in) {
        if (in == null) return;
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0) return;
        String body = in.getStringExtra("testSms");
        if (body == null || body.length() == 0) return;
        in.removeExtra("testSms");
        String code = PickupParser.parseCode(body);
        String station = PickupParser.parseStation(body);
        String id = Store.add(this, code, station, body, "调试");
        Notifier.show(this, id, code, station, body);
        PickupWidget.update(this);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Store.purge(this);
        scanInbox();
        refresh();
    }

    /**
     * 兜底：直接翻收件箱。
     * 短信广播被系统拦掉、App 被强停、或者短信是别的软件写进数据库的，
     * 只要短信还在收件箱里，打开 App 就能补回来。
     */
    private void scanInbox() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Cursor c = null;
        try {
            c = getContentResolver().query(
                    Uri.parse("content://sms/inbox"),
                    new String[]{"body", "date", "address"},
                    null, null, "date DESC");
            if (c == null) return;
            int scanned = 0;
            while (c.moveToNext() && scanned < 40) {
                scanned++;
                String body = c.getString(0);
                long date = c.getLong(1);
                String addr = c.getString(2);
                if (body == null || !PickupParser.isPickup(body)) continue;
                if (Store.hasBody(this, body)) continue;
                String code = PickupParser.parseCode(body);
                String station = PickupParser.parseStation(body);
                String id = Store.addAt(this, code, station, body, addr, date);
                Notifier.show(this, id, code, station, body);
            }
            PickupWidget.update(this);
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.close();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleTestIntent(intent);
        refresh();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    // ---------- 界面 ----------

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(PAPER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(14), dp(20), dp(30));
        sv.addView(root, new ViewGroup.LayoutParams(MATCH, WRAP));

        root.addView(text("今天", 14, MUTED, true));

        header = text("取件", 30, INK, true);
        header.setPadding(0, dp(3), 0, 0);
        root.addView(header);

        subtitle = text("", 13, MUTED, false);
        subtitle.setPadding(0, dp(6), 0, 0);
        root.addView(subtitle);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(filterRow);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(MATCH, WRAP);
        flp.topMargin = dp(12);
        root.addView(hsv, flp);

        banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.VERTICAL);
        banner.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(MATCH, WRAP);
        blp.topMargin = dp(14);
        root.addView(banner, blp);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(MATCH, WRAP);
        llp.topMargin = dp(4);
        root.addView(list, llp);

        TextView foot = text("这个应用只看「取件」类短信，别的短信不读、不上传。",
                12, MUTED, false);
        foot.setPadding(0, dp(22), 0, 0);
        root.addView(foot);

        root.addView(link("开启通知监听：点这里设置", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNotificationSettings();
            }
        }));

        LinearLayout codes = new LinearLayout(this);
        codes.setOrientation(LinearLayout.HORIZONTAL);
        codes.setPadding(0, dp(10), 0, 0);
        TextView tb = link("淘宝身份码", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openTaobaoIdentity();
            }
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        tlp.rightMargin = dp(22);
        codes.addView(tb, tlp);
        codes.addView(link("拼多多身份码", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPddIdentity();
            }
        }));
        root.addView(codes);

        root.addView(link("短信没认出来？手动贴一条", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddDialog();
            }
        }));

        setContentView(sv);
    }

    /** 兜底：把短信原文粘进来，走同一套解析。 */
    private void showAddDialog() {
        final EditText input = new EditText(this);
        input.setHint("把整条短信原文粘进来");
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setMinLines(4);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        int pad = dp(16);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("手动加一条取件")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("加进去", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String body = input.getText().toString().trim();
                        if (body.length() == 0) return;
                        String code = PickupParser.parseCode(body);
                        String station = PickupParser.parseStation(body);
                        String id = Store.add(MainActivity.this, code, station, body, "手动");
                        Notifier.show(MainActivity.this, id, code, station, body);
                        PickupWidget.update(MainActivity.this);
                        refresh();
                    }
                })
                .show();
    }

    private void refresh() {
        List<JSONObject> all = visible();
        int pendingCount = 0;
        for (JSONObject o : all) {
            if (!o.optBoolean("done", false)) pendingCount++;
        }

        list.removeAllViews();
        if (all.isEmpty()) {
            header.setText("现在没有要取的");
            list.addView(emptyCard());
        } else {
            header.setText(pendingCount > 0 ? ("有 " + pendingCount + " 个快递到了") : "都取走了");
            for (int i = 0; i < all.size(); i++) {
                list.addView(card(all.get(i), i == 0));
            }
        }

        SimpleDateFormat f = new SimpleDateFormat("M月d日", Locale.CHINA);
        subtitle.setText(f.format(new Date()) + " · 快递到了会自动跳到这里");

        rebuildFilters();
        checkBanner();

        Intent in = getIntent();
        if (in != null) {
            String speakId = in.getStringExtra("speakId");
            if (speakId != null) {
                in.removeExtra("speakId");
                for (JSONObject o : all) {
                    if (speakId.equals(o.optString("id"))) {
                        speak(o.optString("code"), o.optString("station"));
                        break;
                    }
                }
            }
        }
    }

    /** 按「近 N 天」筛，days=0 是全部。 */
    private List<JSONObject> visible() {
        long cutoff = 0;
        if (days > 0) {
            Calendar c = Calendar.getInstance();
            c.add(Calendar.DAY_OF_YEAR, -(days - 1));
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            cutoff = c.getTimeInMillis();
        }
        List<JSONObject> out = new ArrayList<JSONObject>();
        for (JSONObject o : Store.all(this)) {
            if (o.optLong("time", 0) >= cutoff) out.add(o);
        }
        return out;
    }

    private void rebuildFilters() {
        filterRow.removeAllViews();
        int[] vals = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9};
        for (int v : vals) {
            filterRow.addView(chip(v == 0 ? "全部" : ("近" + v + "天"), v));
        }
    }

    private TextView chip(String label, final int value) {
        boolean on = value == days;
        TextView t = text(label, 14, on ? 0xFFFFFFFF : 0xFF5A6068, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(9), dp(14), dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(on ? 0xFF131519 : 0xFFFFFFFF);
        t.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                days = value;
                refresh();
            }
        });
        return t;
    }

    private View emptyCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(30), dp(20), dp(30));
        c.setBackground(round(0xFFFFFFFF, 24));
        if (Build.VERSION.SDK_INT >= 21) c.setElevation(dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(16);
        c.setLayoutParams(lp);

        TextView t = text("现在没有要取的快递", 19, INK, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);

        TextView s = text("有取件短信了，这里会自动跳出来", 14, MUTED, false);
        s.setGravity(Gravity.CENTER);
        s.setPadding(0, dp(8), 0, 0);
        c.addView(s);
        return c;
    }

    private View card(final JSONObject o, boolean first) {
        if (o.optBoolean("done", false)) return doneCard(o, first);

        final String code = o.optString("code");
        final String station = o.optString("station");
        final String body = o.optString("body");
        final String id = o.optString("id");

        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(12));
        c.setBackground(round(0xFFFFFFFF, 24));
        if (Build.VERSION.SDK_INT >= 21) c.setElevation(dp(3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(first ? 16 : 12);
        c.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = text("取 件 码", 12, MUTED, true);
        if (Build.VERSION.SDK_INT >= 21) label.setLetterSpacing(0.18f);
        top.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        top.addView(text(Times.stamp(o.optLong("time", 0)), 12, MUTED, false));
        c.addView(top);

        TextView codeView = text(code.length() > 0 ? code : "看短信",
                code.length() > 0 ? 42 : 26, INK, true);
        codeView.setMaxLines(1);
        codeView.setPadding(0, dp(4), 0, dp(8));
        if (Build.VERSION.SDK_INT >= 21 && code.length() > 0) {
            codeView.setLetterSpacing(-0.01f);
        }
        c.addView(codeView);

        // 字段行：和手机自带「智能短信」卡片对齐
        String courier = PickupParser.parseCourier(body);
        String waybill = PickupParser.parseWaybill(body);
        if (courier.length() > 0) courier = stripBrand(courier, station);

        int rows = 0;
        if (station.length() > 0) rows += row(c, "取件地址", station);
        if (courier.length() > 0) rows += row(c, "快递公司", courier);
        if (waybill.length() > 0) rows += row(c, "快递单号", waybill);

        if (rows > 0) {
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(MATCH, dp(4));
            c.addView(new View(this), gap);
        }

        if (body.length() > 0) {
            TextView bd = text(body, 13, MUTED, false);
            bd.setPadding(0, dp(7), 0, 0);
            bd.setMaxLines(3);
            bd.setEllipsize(TextUtils.TruncateAt.END);
            c.addView(bd);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        rlp.topMargin = dp(14);
        c.addView(row, rlp);

        Button say = styledBtn("念一遍", 0xFFF1EDE5, 0xFF3A3F46, 15);
        say.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speak(code, station);
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(WRAP, dp(52));
        slp.rightMargin = dp(10);
        row.addView(say, slp);

        Button go = styledBtn("带我去取", GREEN, 0xFFFFFFFF, 18);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                goTo(station);
            }
        });
        row.addView(go, new LinearLayout.LayoutParams(0, dp(52), 1f));

        TextView done = text("已经取走了", 15, MUTED, true);
        done.setGravity(Gravity.CENTER);
        done.setPadding(0, dp(14), 0, dp(4));
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.markDone(MainActivity.this, id);
                Notifier.refresh(MainActivity.this);
                PickupWidget.update(MainActivity.this);
                refresh();
            }
        });
        c.addView(done);

        return c;
    }

    private TextView link(String label, View.OnClickListener l) {
        TextView t = text(label, 12, 0xFF8A8F98, false);
        t.setPadding(0, dp(10), 0, 0);
        t.setOnClickListener(l);
        return t;
    }

    /** 开了通知使用权但服务被系统断了，打开 App 时顺手接回来。 */
    private void rebindListenerIfNeeded() {
        if (Build.VERSION.SDK_INT < 24 || !notifyAccessOn()) return;
        try {
            android.service.notification.NotificationListenerService.requestRebind(
                    new android.content.ComponentName(this, NotifyListener.class));
        } catch (Throwable ignored) {
        }
    }

    private boolean notifyAccessOn() {
        try {
            String flat = android.provider.Settings.Secure.getString(
                    getContentResolver(), "enabled_notification_listeners");
            return flat != null && flat.contains(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void openNotificationSettings() {
        try {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
            Toast.makeText(this, "找到「取件」，打开它", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            toast("这个手机没有通知使用权页面");
        }
    }

    /** 淘宝 → 我的快递 → 身份码 */
    private void openTaobaoIdentity() {
        String lastmile = "https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/last-mile-fe/m-end-school-tab/home";
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "tbopen://m.taobao.com/tbopen/index.html?h5Url=" + Uri.encode(lastmile)));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("没装淘宝");
        }
    }

    /** 拼多多 → 我的 → 包裹 里看身份码 */
    private void openPddIdentity() {
        String[] schemes = {
                "pinduoduo://com.xunmeng.pinduoduo/mdkd/package",
                "pinduoduo://com.xunmeng.pinduoduo/",
                "pinduoduo://"
        };
        for (String u : schemes) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (Throwable ignored) {
            }
        }
        toast("没装拼多多");
    }

    /** 已取走的卡：留在原地变灰，给一个「点错了，恢复」。 */
    private View doneCard(final JSONObject o, boolean first) {
        final String id = o.optString("id");
        final String code = o.optString("code");
        final String station = o.optString("station");

        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(14), dp(18), dp(12));
        c.setBackground(round(0xFFF1EEE7, 24));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(first ? 16 : 10);
        c.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text("已 取 走", 12, 0xFF9AA0A8, true);
        if (Build.VERSION.SDK_INT >= 21) label.setLetterSpacing(0.18f);
        top.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        top.addView(text(Times.stamp(o.optLong("time", 0)), 12, 0xFF9AA0A8, false));
        c.addView(top);

        TextView codeView = text(code.length() > 0 ? code : "已取", 30, 0xFFA8ADB5, true);
        codeView.setMaxLines(1);
        codeView.setPadding(0, dp(2), 0, dp(4));
        if (Build.VERSION.SDK_INT >= 21) codeView.setPaintFlags(
                codeView.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        c.addView(codeView);

        if (station.length() > 0) {
            TextView st = text(station, 14, 0xFFA8ADB5, false);
            st.setMaxLines(1);
            c.addView(st);
        }

        TextView undo = text("点错了？点这里恢复", 15, GREEN, true);
        undo.setGravity(Gravity.CENTER);
        undo.setPadding(0, dp(12), 0, dp(6));
        undo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.markUndone(MainActivity.this, id);
                Notifier.refresh(MainActivity.this);
                PickupWidget.update(MainActivity.this);
                refresh();
            }
        });
        c.addView(undo);

        TextView hint = text("三天后自动清掉", 11, 0xFFBFC4CB, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, dp(2));
        c.addView(hint);
        return c;
    }

    /** 一行「标签 值」，返回 1 供计数。 */
    private int row(LinearLayout parent, String label, String value) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(8), 0, 0);

        TextView l = text(label, 14, MUTED, false);
        l.setWidth(dp(78));
        r.addView(l);

        TextView v = text(value, 16, INK, true);
        v.setMaxLines(2);
        r.addView(v, new LinearLayout.LayoutParams(0, WRAP, 1f));

        parent.addView(r);
        return 1;
    }

    /** 「京东快递」和取件点重复时只留一个。 */
    private String stripBrand(String courier, String station) {
        if (station.length() == 0) return courier;
        if (station.contains(courier) || station.equals(courier)) return "";
        if (station.length() >= 2 && station.startsWith(courier.substring(0, 2))) return "";
        return courier;
    }

    private void checkBanner() {
        boolean ok = true;
        if (Build.VERSION.SDK_INT >= 23) {
            ok = checkSelfPermission(Manifest.permission.RECEIVE_SMS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        banner.removeAllViews();
        if (ok) {
            banner.setVisibility(View.GONE);
            return;
        }
        banner.setVisibility(View.VISIBLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.setBackground(round(0xFFFFF0E2, 18));
        box.addView(text("没开短信权限，收不到取件码", 15, 0xFF9A3412, true));
        TextView s = text("点这里去打开", 13, 0xFF9A3412, false);
        s.setPadding(0, dp(4), 0, 0);
        box.addView(s);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askPermissions();
            }
        });
        banner.addView(box);
    }

    // ---------- 动作 ----------

    private void speak(String code, String station) {
        if (!ttsReady) {
            toast("手机上还没装中文语音，念不了");
            return;
        }
        StringBuilder s = new StringBuilder("有快递到了。");
        if (!TextUtils.isEmpty(station)) s.append("在").append(station).append("。");
        if (!TextUtils.isEmpty(code)) s.append("取件码，").append(code.replace("-", "杠")).append("。");
        s.append("到店报这个码就行。");
        try {
            if (Build.VERSION.SDK_INT >= 21) {
                tts.speak(s.toString(), TextToSpeech.QUEUE_FLUSH, null, "pickup");
            } else {
                tts.speak(s.toString(), TextToSpeech.QUEUE_FLUSH, null);
            }
        } catch (Throwable ignored) {
        }
    }

    private void goTo(String station) {
        String q = TextUtils.isEmpty(station) ? "菜鸟驿站" : station;
        String e = Uri.encode(q);
        String[] uris = new String[]{
                "geo:0,0?q=" + e,
                "androidamap://keywordNavi?sourceApplication=qujian&keyword=" + e,
                "baidumap://map/geocoder?address=" + e + "&src=qujian"
        };
        for (String u : uris) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (Throwable ignored) {
            }
        }
        toast("手机上没装地图，把取件码报给店员就行");
    }

    private void askPermissions() {
        if (Build.VERSION.SDK_INT < 23) return;
        List<String> need = new ArrayList<String>();
        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECEIVE_SMS);
        }
        if (checkSelfPermission(Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.READ_SMS);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            need.add("android.permission.POST_NOTIFICATIONS");
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        checkBanner();
    }

    // ---------- 小工具 ----------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    private Button styledBtn(String s, int bg, int fg, int sp) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setPadding(dp(14), 0, dp(14), 0);
        b.setBackground(round(bg, 16));
        if (Build.VERSION.SDK_INT >= 21) {
            b.setStateListAnimator(null);
            b.setElevation(0f);
        }
        return b;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    // ---------- 小工具 ----------

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
