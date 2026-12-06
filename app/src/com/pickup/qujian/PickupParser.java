package com.pickup.qujian;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 只认「快递到站」这一类短信，其余一律忽略。
 *
 * 真实短信里取件码的写法五花八门，实测至少这几种：
 *   取件码8-2-1234 / 取件码：10-2-0433 / 取件码为123456 / 凭取件码68953562
 *   请 18:00 前凭 17-1-4137 取件      ← 没有「取件码」三个字
 *   取件凭证 915V317                  ← 京东
 *   编号16-3
 */
public final class PickupParser {

    /** 取件码的「形状」：1-2-1234 / 8-1234 / 123456 / D-1234 / 915V317 */
    private static final String CODE =
            "([0-9A-Za-z]{1,4}-[0-9]{1,4}-[0-9]{3,4}"      // 1-2-1234
                    + "|[0-9]{1,3}-[0-9]{2,6}"                       // 45-205
                    + "|[0-9]{4,8}"                                  // 68953562 / 8821
                    + "|[0-9]{1,4}[A-Za-z][0-9]{1,6}"                // 915V317（京东取件凭证）
                    + "|[A-Za-z]{1,4}[0-9]{2,8}"
                    + "|[A-Za-z]-[0-9]{3,6})";                       // D-1234

    private static final Pattern P_QUJIAN_MA = Pattern.compile("取件码[^0-9A-Za-z]{0,6}" + CODE);
    private static final Pattern P_PINGQU = Pattern.compile("凭[^0-9A-Za-z]{0,4}" + CODE);
    private static final Pattern P_PINGZHENG = Pattern.compile("取件凭证[^0-9A-Za-z]{0,4}" + CODE);
    private static final Pattern P_BIANHAO = Pattern.compile("编号[^0-9]{0,4}([0-9]{1,3}-[0-9]{1,3})");

    private static final Pattern TAG = Pattern.compile("【([^】]{2,20})】");
    /** 截断「已放至 / 位于 / 在」这类动词，只留地点名。 */
    private static final Pattern STOP = Pattern.compile(".*(?:至|在|于|放|到|存|取|送|:)");

    /** 从强到弱，先匹配到的先用。 */
    private static final String[] STORE_KEYS = {
            "驿站", "快递柜", "智能柜", "自提柜", "自提点", "代收点", "服务点",
            "便利店", "超市", "门市", "小卖部", "收发室", "店", "柜"
    };

    private static final String[][] COURIERS = {
            {"中通", "中通快递"},
            {"申通", "申通快递"},
            {"圆通", "圆通速递"},
            {"韵达", "韵达快递"},
            {"顺丰", "顺丰速运"},
            {"京东", "京东物流"},
            {"极兔", "极兔速递"},
            {"百世", "百世快递"},
            {"德邦", "德邦快递"},
            {"天天", "天天快递"},
            {"宅急送", "宅急送"},
            {"EMS", "EMS"},
            {"邮政", "中国邮政"},
    };

    /** 有明确前缀的，4 位也算（「快递单号2281」）。 */
    private static final Pattern WAYBILL_STRONG = Pattern.compile(
            "(?:快递单号|物流单号|运单号|运单)[^0-9A-Za-z]{0,4}([A-Za-z0-9]{4,20})");
    /** 光写「单号」的，得够长，免得把订单号、手机号算进来。 */
    private static final Pattern WAYBILL_WEAK = Pattern.compile(
            "(?<!订)单号[^0-9A-Za-z]{0,4}([A-Za-z0-9]{10,20})");

    private PickupParser() {
    }

    /** 全角转半角，破折号统一成 '-'，方便后续正则。 */
    public static String normalize(String s) {
        if (s == null) return "";
        return s.replace('：', ':')
                .replace('－', '-')
                .replace('—', '-')
                .replace('–', '-')
                .replace('　', ' ')
                .trim();
    }

    public static boolean isPickup(String body) {
        String b = normalize(body);
        if (b.length() == 0) return false;

        boolean codeWord = b.contains("取件码") || b.contains("取件凭证");

        if (b.contains("验证码") && !codeWord) return false;

        boolean ad = b.contains("退订") || b.contains("中奖") || b.contains("贷款")
                || b.contains("点击") || b.contains("优惠");
        if (ad && !codeWord && !b.contains("驿站")) return false;

        boolean shipping = b.contains("已发货") || b.contains("已寄出")
                || b.contains("运输中") || b.contains("派送中");
        if (shipping && !codeWord && !b.contains("驿站")) return false;

        if (codeWord) return true;

        boolean place = b.contains("驿站") || b.contains("快递柜") || b.contains("智能柜")
                || b.contains("自提柜") || b.contains("自提点") || b.contains("代收点")
                || b.contains("服务点") || b.contains("菜鸟") || b.contains("丰巢")
                || b.contains("兔喜") || b.contains("便利店") || b.contains("超市")
                || b.contains("门市") || b.contains("小卖部") || b.contains("收发室");

        boolean arrived = b.contains("已到") || b.contains("到达") || b.contains("已放")
                || b.contains("已存") || b.contains("存入") || b.contains("放到")
                || b.contains("可取") || b.contains("领取");

        if (place && arrived) return true;
        if (place && codeLike(b).length() > 0) return true;

        // 「快件已到…请凭手机号或运单号取件」这种没有取件码的
        if (b.contains("取件") && arrived
                && (b.contains("快件") || b.contains("包裹") || b.contains("快递"))) {
            return true;
        }

        // 有明确快递公司 + 到站 + 让你取件
        if (parseCourier(b).length() > 0 && arrived && b.contains("取件")) {
            return true;
        }

        // 「包裹已到…编号16-3」这种：有包裹有到站，还给了一串码
        if (arrived && (b.contains("包裹") || b.contains("快件") || b.contains("快递"))
                && parseCode(b).length() > 0) {
            return true;
        }
        return false;
    }

    public static String parseCode(String body) {
        String b = normalize(body);
        String v = first(P_QUJIAN_MA, b);
        if (v != null) return v;
        v = first(P_PINGZHENG, b);
        if (v != null) return v;
        v = first(P_BIANHAO, b);
        if (v != null) return v;
        v = first(P_PINGQU, b);
        if (v != null) return v;
        return codeLike(b);
    }

    /** 光秃秃一串码，靠形状认（「菜鸟快递1-2-1456」这种）。 */
    private static String codeLike(String b) {
        Matcher m = Pattern.compile(
                "(?:^|[^0-9A-Za-z])([0-9]{1,2}-[0-9]{1,2}-[0-9]{3,4})(?:[^0-9]|$)").matcher(b);
        if (m.find()) return m.group(1);
        return "";
    }

    /** 先去掉【菜鸟驿站】这类标签，再从正文里找具体门店名。 */
    public static String parseStation(String body) {
        String raw = normalize(body);
        String plain = TAG.matcher(raw).replaceAll(" ");

        for (String key : STORE_KEYS) {
            int at = plain.lastIndexOf(key);
            if (at < 0) continue;
            boolean address = key.equals("店") || key.equals("自提点")
                    || key.equals("收发室") || key.equals("代收点");
            int from = Math.max(0, at - (address ? 20 : 12));
            String head = plain.substring(from, at);
            Matcher m = STOP.matcher(head);
            if (m.find()) head = head.substring(m.end());
            head = head.replaceAll("^[\\s,，:：的]+", "").trim();
            if (head.length() < 2) {
                head = plain.substring(Math.max(0, at - 6), at).trim();
            }
            String full = (head + key).replaceAll("\\s+", "");
            for (String sep : new String[]{"，", ",", "。", "；", ";"}) {
                int cut = full.indexOf(sep);
                if (cut > 2) {
                    full = full.substring(0, cut);
                    break;
                }
            }
            if (full.length() >= 3) return full;
        }

        String tag = first(TAG, raw);
        // 标签是公司名（【京东快递】）就别当取件点，交给快递公司字段
        if (tag != null && parseCourier(tag).length() == 0) return tag;
        return "";
    }

    /** 快递公司，认不出来就空。 */
    public static String parseCourier(String body) {
        String b = normalize(body);
        for (String[] c : COURIERS) {
            if (b.contains(c[0])) return c[1];
        }
        return "";
    }

    /** 快递单号（运单号），认不出来就空。 */
    public static String parseWaybill(String body) {
        String b = normalize(body);
        Matcher m = WAYBILL_STRONG.matcher(b);
        if (m.find()) return m.group(1);
        m = WAYBILL_WEAK.matcher(b);
        if (m.find()) return m.group(1);
        return "";
    }

    private static String first(Pattern p, String s) {
        Matcher m = p.matcher(s);
        if (m.find()) {
            String g = m.group(1);
            return g == null ? null : g.trim();
        }
        return null;
    }
}
