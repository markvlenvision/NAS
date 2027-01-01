package com.mark.nas.service;

import java.nio.file.Path;
import java.util.Optional;

/**
 * 描述：迅雷 CID 字幕下载服务实现
 * 根据视频文件计算 CID，查询迅雷字幕候选并统一命名为 <视频主文件名>.zh.<后缀> 保存。
 *
 * @author markvlenvision
 */
public interface XunleiSubDownloadService {

    Optional<Path> downloadSubtitle(Path videoPath);

}