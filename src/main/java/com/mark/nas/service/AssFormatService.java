package com.mark.nas.service;

import com.mark.nas.enums.Resolution;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 外部 ASS / SSA 字幕样式归一化服务：
 * 替换头部样式模板、清理多余内联特效、合并同时间轴双语事件并输出统一 ASS 格式。
 */
public interface AssFormatService {

    void format(Path sourceAssPath, Path targetAssPath) throws IOException;

    void format(Path sourceAssPath, Path targetAssPath, Resolution resolution) throws IOException;

    void format(Path sourceAssPath, Path targetAssPath, int videoHeight) throws IOException;

    void format(Path sourceAssPath, Path targetAssPath, String hint) throws IOException;

    String formatAssContent(byte[] assBytes, Resolution resolution) throws IOException;

    String formatAssContent(byte[] assBytes, int videoHeight) throws IOException;

    String formatAssContent(byte[] assBytes, String hint) throws IOException;
}