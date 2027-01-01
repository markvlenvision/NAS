package com.mark.nas.enums;

import java.util.Locale;

/**
 * 字幕模板分辨率枚举。
 */
public enum Resolution {
    P1080("/templates/header-1080P.ass"),
    P2160("/templates/header-2160P.ass");

    private final String templatePath;

    Resolution(String templatePath) {
        this.templatePath = templatePath;
    }

    /**
     * 获取当前分辨率对应的 ASS 模板类路径。
     */
    public String templatePath() {
        return templatePath;
    }

    /**
     * 根据视频垂直分辨率（高度）自动匹配模板：高度大于等于 1600 视为 2160p（4K），否则默认 1080p。
     */
    public static Resolution fromHeight(int height) {
        return height >= 1600 ? P2160 : P1080;
    }

    /**
     * 根据分辨率标识或文件名自动匹配模板（支持 2160 / 4K / UHD 关键字）。
     */
    public static Resolution fromHint(String hint) {
        if (hint == null || hint.isBlank()) {
            return P1080;
        }
        String lower = hint.toLowerCase(Locale.ROOT);
        return (lower.contains("2160") || lower.contains("4k") || lower.contains("uhd"))
                ? P2160
                : P1080;
    }
}