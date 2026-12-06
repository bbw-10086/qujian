package com.pickup.qujian;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 短信时间的显示方式：
 *   今天 20:54 / 昨天 18:30 / 两天前 09:12 / 一个星期前 18:30 / 十天前 11:02
 * 超过 30 天直接给日期，因为「四十天前」没人算得过来。
 */
public final class Times {

    private static final String[] DIGIT = {
            "零", "一", "二", "三", "四", "五", "六", "七", "八", "九"
    };

    private Times() {
    }

    public static String stamp(long t) {
        if (t <= 0) return "";
        if (dayDiff(t, System.currentTimeMillis()) > 30) {
            return new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(t));
        }
        return shortStamp(t) + " " + new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(t));
    }

    /** 只要前半个：「今天」「昨天」「三天前」。 */
    public static String shortStamp(long t) {
        if (t <= 0) return "";
        long days = dayDiff(t, System.currentTimeMillis());
        if (days <= 0) return "今天";
        if (days == 1) return "昨天";
        if (days == 7) return "一个星期前";
        if (days == 14) return "两个星期前";
        if (days > 30) return new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date(t));
        return cn(days) + "天前";
    }

    /** 按「日历天」算差，不是按 24 小时算。 */
    private static long dayDiff(long from, long to) {
        return Math.round((midnight(to) - midnight(from)) / 86400000.0);
    }

    private static long midnight(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static String cn(long n) {
        if (n < 10) return DIGIT[(int) n];
        if (n == 10) return "十";
        if (n < 20) return "十" + DIGIT[(int) (n - 10)];
        long tens = n / 10;
        long ones = n % 10;
        return DIGIT[(int) tens] + "十" + (ones == 0 ? "" : DIGIT[(int) ones]);
    }
}
