package com.mark.nas.service;

import com.mark.nas.entity.openSubtitles.*;

import java.nio.file.Path;

/**
 * 描述：OpenSubtitles API
 * @author markvlenvision
 */
public interface OpenSubtitlesService {


    LoginResponse login();

    SubtitleSearchResponse searchSubtitles(SubtitleSearchRequest req);

    DownloadResponse requestDownloadLink(DownloadRequest downloadReq);

    Path downloadSubtitleToFile(Integer fileId, Path targetDir, String saveName);
}