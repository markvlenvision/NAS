package com.mark.nas.entity.xunleiSubtitles;


import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@NoArgsConstructor
public class XunleiSubItem {

    /** 字幕文件自身 CID */
    private String scid;

    /** 字幕原始文件名 */
    private String sname;

    /** 字幕语言描述，如 "简体&英语"、"简体中文" */
    private String language;

    /** 字幕评分（接口中常为字符串形式，如 "3"） */
    private String rate;

    /** 字幕下载地址（Gson 会自动反转义 \/） */
    private String surl;

    /** 投票数 / 热度 */
    private Integer svote;

    /** 匹配偏移量 */
    private Long roffset;
}
