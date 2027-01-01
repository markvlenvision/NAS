package com.mark.nas.service;

import com.mark.nas.entity.response.VideoInfo;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * 描述：字幕库
 *
 * @author markvlenvision
 */
public interface ZimukuService {

    Optional<Path> downloadSubtitles(String keyword, VideoInfo videoInfo, Path targetPath);

    List<String> getDownloadHref(String keyword);

    String fetchHomeHtml();

    String searchSubtitles(String keyword);
}