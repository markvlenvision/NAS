package com.mark.nas.service;

import com.mark.nas.enums.Resolution;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

public interface SrtToAssService {



    void convert(Path srtPath, Path assPath) throws IOException;

    void convert(Path srtPath, Path assPath, Resolution resolution) throws IOException;

    void convert(Path srtPath, Path assPath, int videoHeight) throws IOException;

    void convert(Path srtPath, Path assPath, String hint) throws IOException;

    String convertToAssContent(byte[] srtBytes, Resolution resolution) throws IOException;

    String convertToAssContent(byte[] srtBytes, int videoHeight) throws IOException;

    String convertToAssContent(byte[] srtBytes, String hint) throws IOException;
}