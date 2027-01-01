package com.mark.nas.enums;

/**
 * 页面挑战类型枚举。
 */

public enum ChallengeType {
    /**
     * 无挑战，正常业务页面。
     */
    NONE,
    /**
     * BMP Base64 图片验证码挑战。
     */
    BMP_CAPTCHA,
    /**
     * JS 跳转或其他未知挑战（当前不支持自动识别）。
     */
    JS_OR_UNKNOWN
}