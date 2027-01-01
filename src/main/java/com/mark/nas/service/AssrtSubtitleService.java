package com.mark.nas.service;

import java.nio.file.Path;
import java.util.Optional;

public interface  AssrtSubtitleService {

    public  Optional<Path> fetchAndSaveForVideo(Path videoPath, String videoName);

    public  int getRemainingQuota();

    public  Optional<Integer> searchBestSubtitleId(String videoFileName);

    public  Path downloadAndRename(int subId, Path videoPath);
}
