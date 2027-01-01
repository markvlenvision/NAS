package com.mark.nas.entity.openSubtitles;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DownloadRequest {
    /** 必填：来自搜索结果 files[].file_id */
    @JsonProperty("file_id")
    private Integer fileId;
    /** 可选：字幕格式，如 srt, ass, vtt */
    @JsonProperty("sub_format")
    private String subFormat;
    /** 可选：期望的文件名 */
    @JsonProperty("file_name")
    private String fileName;
    /** 可选：输入帧率（帧率转换时必填） */
    @JsonProperty("in_fps")
    private Double inFps;
    /** 可选：输出帧率（帧率转换时必填） */
    @JsonProperty("out_fps")
    private Double outFps;
    /** 可选：时间轴偏移秒数 */
    private Double timeshift;
    /** 可选：强制下载响应头 */
    @JsonProperty("force_download")
    private Boolean forceDownload;
}