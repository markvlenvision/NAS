package com.mark.nas.service;

import java.io.IOException;

/**
 * 描述：字幕下载服务
 * @author markvlenvision
 */
public interface SubDownloadService {

    void downloadSubtitle() throws IOException, InterruptedException;
}