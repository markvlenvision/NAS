package com.mark.nas.common;

import cn.hutool.core.util.StrUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * 字幕组来源权重表。
 * 权重语义：T1=100 老牌综合，T2=85 垂直高口碑，T3=70 细分小组，T4=30/20 通用兜底。
 * 选优时权重高者优先，同级再比"双语 > 下载量"。
 */
public final class SubtitleSourceWeights {

    /** 权重等级常量，调整档位只改这里。 */
    public static final int TIER_1 = 100;
    public static final int TIER_2 = 85;
    public static final int TIER_3 = 70;
    public static final int TIER_4_GENERAL = 30;
    public static final int TIER_4_FALLBACK = 20;

    private static final Map<String, Integer> WEIGHTS = init();

    private SubtitleSourceWeights() {
    }

    /**
     * 查询字幕组权重，未知来源返回 0。
     * 支持精确匹配（已归一化）与联合组（"A&B" 取子组最高分）。
     */
    public static int weight(String source) {
        if (StrUtil.isBlank(source)) {
            return 0;
        }
        String key = normalize(source);
        Integer exact = WEIGHTS.get(key);
        if (exact != null) {
            return exact;
        }
        if (key.contains("&")) {
            int best = 0;
            for (String part : key.split("&")) {
                Integer hit = WEIGHTS.get(part);
                if (hit == null) {
                    hit = WEIGHTS.get(part + "字幕组");
                }
                if (hit != null) {
                    best = Math.max(best, hit);
                }
            }
            return best;
        }
        return 0;
    }

    private static Map<String, Integer> init() {
        Map<String, Integer> map = new HashMap<>();

        // T1：老牌综合 / 高可信度
        register(map, TIER_1,
                "伊甸园字幕组", "YYeTs字幕组", "圣城家园SCG字幕组", "破烂熊字幕组",
                "深影字幕组", "TLF字幕组", "风软字幕组", "cmct字幕组"
        );
        // T2：垂直高口碑 / 压制与译制主力
        register(map, TIER_2,
                "CHD字幕组", "WiKi字幕组", "OurBits字幕组", "猪猪字幕组",
                "纪录片之家字幕组", "SLOMO字幕组", "追新番字幕组", "日菁字幕组",
                "远鉴字幕组", "漫游字幕组", "TSKS韩剧社", "Orange字幕组",
                "弯弯字幕组", "幻月字幕组", "P.T.字幕组", "豆瓣电影字幕翻译2.0小组"
        );
        // T3：联合组 / 细分小组
        register(map, TIER_3,
                "电波字幕组", "夏末秋字幕组", "SSK字幕组", "极光字幕组", "GA字幕组",
                "同志肥皂盒字幕组", "迪幻字幕组", "第三楼字幕网", "H-SGDK字幕组",
                "耐卡字幕组", "TalkShowCN字幕组", "TLF水渠修改部", "百度悬疑片吧字幕组",
                "树屋字幕组", "MAET字幕组", "F.I.X字幕侠", "零点字幕组", "拉风字幕组",
                "UnIon字幕组", "囧夏字幕组", "佳影字幕组", "桃桃字幕组", "花火字幕组",
                "衣柜字幕组", "原味字幕组", "COD字幕组", "三角字幕组", "逗号字幕组",
                "大家字幕组", "EF字幕组", "奇遇字幕组", "独立字幕组", "MapleiF字幕组",
                "伊恩麦凯伦字幕组", "Subbt论坛", "任性字幕组", "独立鱼字幕组", "首发字幕组",
                "风骨字幕组", "天天字幕组", "大蚕豆字幕组", "蓝血字幕组", "绿箭字幕组",
                "非人类字幕组", "地平线字幕组", "启点字幕组", "华莱士字幕组", "海盗字幕组",
                "苏打字幕组", "空白页字幕组", "闪电字幕组", "Fantopia字幕组", "药丸字幕组",
                "摆渡字幕组", "提莫字幕组", "搜游字幕组", "蔬菜字幕组", "小愿8压制组",
                "随缘字幕组", "TopGear字幕组", "擦枪字幕组", "十三线字幕组", "Classic字幕组",
                "立青映画字幕组", "光速字幕组", "HAFEN字幕组", "D.A军字幕组", "天空字幕组",
                "LOT译者联盟", "DN字幕组", "四月字幕组", "远鉴&Orange字幕组",
                "远鉴&D.A军字幕组", "远鉴&弯弯字幕组", "ANON匿名字幕组", "万胜字幕组",
                "大洪水字幕组", "NEW字幕组", "查无此字幕组", "贝壳字幕组", "无界字幕组",
                "漫迪字幕组", "邪影字幕组", "VisionWanda字幕组", "Movie丶徒字幕组",
                "炸鱼薯条字幕组", "星际迷航中国字幕组", "出格字幕组", "异见者字幕组",
                "佬友字幕组", "浪夙铭字幕组", "影世绘字幕组", "蒙太奇字幕组",
                "非典型字幕组", "冷筱筱字幕组", "游戏魂字幕组"
        );
        // T4：通用来源兜底
        register(map, TIER_4_GENERAL, "个人原创翻译", "校订翻译");
        register(map, TIER_4_FALLBACK, "转载/未知/其他");

        return Map.copyOf(map);
    }

    private static void register(Map<String, Integer> map, int weight, String... names) {
        for (String name : names) {
            map.put(normalize(name), weight);
        }
    }

    private static String normalize(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = Character.toLowerCase(raw.charAt(i));
            if (Character.isWhitespace(c) || c == '\u00A0') {
                continue;
            }
            sb.append(toSimplifiedChar(c));
        }
        return sb.toString();
    }

    private static char toSimplifiedChar(char c) {
        return switch (c) {
            case '組' -> '组';
            case '懸' -> '悬';
            case '萬' -> '万';
            case '勝' -> '胜';
            case '殺' -> '杀';
            case '臺' -> '台';
            default -> c;
        };
    }
}