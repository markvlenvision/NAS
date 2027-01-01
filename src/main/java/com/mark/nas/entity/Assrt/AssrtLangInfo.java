package com.mark.nas.entity.Assrt;

import lombok.Data;
import java.util.Map;

/**
 * ASSRT 字幕语言信息
 */
@Data
public class AssrtLangInfo {
    /** 语言文字描述（如：英 简 繁 双语） */
    private String desc;
    /** 语言标记映射（如 langdou、langchs、langcht、langeng） */
    private Map<String, Boolean> langlist;
}