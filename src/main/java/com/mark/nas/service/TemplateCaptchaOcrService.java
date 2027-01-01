package com.mark.nas.service;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 描述：纯Java验证码识别
 * @author markvlenvision
 */
public interface TemplateCaptchaOcrService {

    void loadTemplates(Path templateDir) throws IOException;

    String recognizeBase64(String base64) throws IOException;
}