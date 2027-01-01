package com.mark.nas.entity.xunleiSubtitles;


import lombok.Data;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@Data
public class SubtitleCandidate {
    /** 字幕下载地址 */
    public String downloadUrl;

    /** 规范化后的字幕文件后缀（如 srt、ass） */
    public String extension;
}

