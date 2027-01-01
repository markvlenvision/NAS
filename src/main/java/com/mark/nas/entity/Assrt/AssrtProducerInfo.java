package com.mark.nas.entity.Assrt;

import lombok.Data;

/**
 * ASSRT 字幕制作与发布人信息（sub/detail 接口返回）
 */
@Data
public class AssrtProducerInfo {
    /** 制作者 */
    private String producer;
    /** 校订者 */
    private String verifier;
    /** 字幕来源 */
    private String source;
    /** 上传者 */
    private String uploader;
}