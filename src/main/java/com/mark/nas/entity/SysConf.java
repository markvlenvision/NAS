package com.mark.nas.entity;

import com.mark.nas.entity.Assrt.Assrt;
import com.mark.nas.entity.BaiduOcr.BaiduOcr;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author zhanghanqing
 */
@NoArgsConstructor
@Data
public class SysConf {

    private Tmdb tmdb;
    private AppSettings appSettings;
    private OpenSubtitles openSubtitles;
    private Assrt assrt;
    private BaiduOcr baiduOcr;
}