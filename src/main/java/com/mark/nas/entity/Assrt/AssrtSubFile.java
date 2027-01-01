package com.mark.nas.entity.Assrt;

import com.google.gson.annotations.SerializedName;
import lombok.Data;

/**
 * ASSRT 字幕压缩包内单文件条目
 */
@Data
public class AssrtSubFile {
    /** 文件名 */
    @SerializedName("f")
    private String fileName;

    /** 文件大小（带单位字符串，如 "174KB"） */
    @SerializedName("s")
    private String size;

    /** 该单文件的实时解压下载直链（sub/detail 接口返回） */
    private String url;
}