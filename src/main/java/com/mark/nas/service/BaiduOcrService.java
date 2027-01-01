package com.mark.nas.service;

/**
 * 描述：百度 OCR（高精度版）
 * @author markvlenvision
 */
public interface BaiduOcrService {

    String recognizeBase64(String base64OrDataUrl);
}