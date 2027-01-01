package com.mark.nas.entity.Zimuku;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SubtitleItem {


    /**
     * 字幕标题
     */
    private String title;

    /**
     * 详情页链接（已补全协议/域名）
     */
    private String href;


    //格式标签（SRT / ASS/SSA 等）
    private List<String> formats;

    /**
     * 第一个 td 中的格式标签（如 SRT、ASS/SSA、SUP）
     */
    private String source;

    /**
     * 第二个 td 中多个 img 的 alt（如 简体中文、繁體中文、English、双语）
     */
    private List<String> langs;

    /**
     * 第三个 td 的 data-original-title（质量/说明）
     */
    private Integer quality;

    /**
     * 第四个 td 的下载量文字（如 403、3.9万）
     */
    private Integer downloads;

    /**
     * 第五个 td 提取出的日期（如 11月4日、25/5/9）
     */
    private String date;
}
