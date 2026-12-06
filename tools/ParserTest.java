package com.pickup.qujian;

/** 用真实的快递短信模板跑解析，直接 java 跑，不用装到手机。 */
public class ParserTest {

    static int pass = 0, fail = 0;

    public static class Case {
        String body, expectCode, expectStationPart;

        Case(String body, String expectCode, String expectStationPart) {
            this.body = body;
            this.expectCode = expectCode;
            this.expectStationPart = expectStationPart;
        }
    }

    public static void main(String[] args) {
        Case[] cases = new Case[]{
                new Case("【菜鸟驿站】您的百世快递包裹已到达郑州花半里东区3号楼2单元，18:00前凭5-1-6046取，取件戳c.tb.cn/abc",
                        "5-1-6046", ""),
                new Case("【菜鸟驿站】您的邮政包裹已到北京市朝阳区三三大道2栋102室店，请20:00前凭5-1-6046取件，详询15375428327",
                        "5-1-6046", "102室店"),
                new Case("【菜鸟驿站】您的中通包裹已到北京市朝阳区三三大道2栋102室店，请20:00前凭1-3-9884取件，详询15375428327",
                        "1-3-9884", "102室店"),
                new Case("【丰巢】凭取件码68953562至 丰巢柜领取，运单后六位563648，超时产生费用",
                        "68953562", "丰巢"),
                new Case("【京东快递】取件凭证 915V317，请到京东站点领取",
                        "915V317", ""),
                new Case("【菜鸟驿站】您的中通快递包裹已到东方学院体育馆旁乐收菜鸟驿站，请 18:00 前凭 17-1-4137 取件，详询 15546010207",
                        "17-1-4137", "菜鸟驿站"),
                new Case("【邮政】您的快件已派送至光明路自提点，自提点电话：13827611234，请您凭取件码领取快件，邮政小包 98312941234123请凭取件码 45-205取件",
                        "45-205", ""),
                new Case("【丰巢】您有一份快递存入丰巢快递箱，您的取件码为123456，请您及时领取",
                        "123456", "丰巢"),
                new Case("【闪电快递】您的包裹已到文正学院学生广场叶子干锅隔壁，编号16-3，联系电话15995720000",
                        "16-3", ""),
                new Case("【菜鸟驿站】您的圆通包裹已到幸福小区菜鸟驿站，取件码10-2-0433，送货上门点 m.tb.cn/E.jHctob",
                        "10-2-0433", "菜鸟驿站"),
                new Case("【菜鸟驿站】您的申通快递包裹已放至金茂悦北门菜鸟驿站，取件码8-2-1234，请及时领取。",
                        "8-2-1234", "菜鸟驿站"),
                new Case("【取件提醒】您的申通快递 777223048236217已到菜鸟驿站 东方学院体育馆旁乐收菜鸟驿站，请凭手机号或运单号取件",
                        "", "菜鸟驿站"),
                new Case("【韵达速递】您的快件已到幸福里小区收发室，请凭手机号或运单号取件，单号463574203264731",
                        "", ""),
                new Case("菜鸟快递1-2-1456",
                        "1-2-1456", ""),
                new Case("【申通快递】您的快件已存放在永济路林林超市，取件码2-1-1075，快递单号2281，请及时领取。",
                        "2-1-1075", "永济路林林超市"),
        };

        for (int i = 0; i < cases.length; i++) {
            Case c = cases[i];
            boolean pickup = PickupParser.isPickup(c.body);
            String code = PickupParser.parseCode(c.body);
            String station = PickupParser.parseStation(c.body);
            String courier = PickupParser.parseCourier(c.body);
            String waybill = PickupParser.parseWaybill(c.body);

            boolean ok = pickup
                    && code.equals(c.expectCode)
                    && (c.expectStationPart.isEmpty() || station.contains(c.expectStationPart));

            System.out.println((ok ? "PASS " : "FAIL ") + (i + 1) + ". " + c.body);
            System.out.println("      取件=" + pickup + "  码=[" + code + "](要[" + c.expectCode + "])"
                    + "  点=[" + station + "]" + (c.expectStationPart.isEmpty() ? "" : "(要含[" + c.expectStationPart + "])")
                    + "  快递=" + courier + "  单号=" + waybill);
            if (ok) pass++; else fail++;
        }

        // 反例：这些必须不算取件
        String[] negatives = {
                "【中国移动】您的验证码是498086，5分钟内有效，请勿泄露。",
                "【抖音】诚邀你参与抖音体验调研，完成只需2分钟，点击 https://zjinfo.cn/x 拒收请回复R",
                "【京东】您的订单已发货，快递单号JD0123456789，预计明天送达",
                "【农业银行】您尾号7979账户12月04日11:10完成支付宝交易人民币-10.00，余额444.60",
                "【中通快递】您的快递已发出，快递单号77812345678901，请注意查收。",
                "【菜鸟】您的包裹正在运输中，运单号462103004350558，预计明天到达。",
        };
        for (String n : negatives) {
            boolean pickup = PickupParser.isPickup(n);
            boolean ok = !pickup;
            System.out.println((ok ? "PASS " : "FAIL ") + "反例：" + n.substring(0, Math.min(28, n.length())) + "… → 取件=" + pickup);
            if (ok) pass++; else fail++;
        }

        System.out.println("\n通过 " + pass + "，失败 " + fail);
        if (fail > 0) System.exit(1);
    }
}
