package com.mark.nas.config;

import com.mark.nas.entity.SysConf;
import com.mark.nas.util.FileUtils;
import com.mark.nas.util.JsonUtil;
import jakarta.annotation.PostConstruct;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

@Slf4j
@Component
public class SysConfigManager {

    @Value("${conf-path}")
    private String confPath;

    private volatile SysConf sysConf;

    @PostConstruct
    public void init() {
        reload();
    }

    /**
     * 重新加载配置文件（支持运行期间修改配置文件后热刷新）
     */
    @SneakyThrows
    public synchronized SysConf reload() {
        String content = FileUtils.readFile(confPath);
        SysConf parsed = JsonUtil.fromJson(content, SysConf.class);
        this.sysConf = parsed;
        return parsed;
    }

    /**
     * 获取当前配置（若未初始化则自动加载）
     */
    public SysConf getConfig() {
        if (sysConf == null) {
            return reload();
        }
        return sysConf;
    }

    // --- 常用配置便捷方法（直接给各 ServiceImpl 调用） ---

    public String getTmdbToken() {
        SysConf conf = getConfig();
        return conf != null && conf.getTmdb() != null ? conf.getTmdb().getToken() : null;
    }

    public String getDownloadDir() {
        return appendSlash(getConfig().getAppSettings().getDownloadDir());
    }

    public String getTvDir() {
        return appendSlash(getConfig().getAppSettings().getTvDir());
    }

    public String getMovieDir() {
        return appendSlash(getConfig().getAppSettings().getMovieDir());
    }

    public List<String> getDeleteTextList() {
        SysConf conf = getConfig();
        if (conf == null || conf.getAppSettings() == null || conf.getAppSettings().getDeleteText() == null) {
            return Collections.emptyList();
        }
        return conf.getAppSettings().getDeleteText();
    }

    private String appendSlash(String dir) {
        if (dir == null) {
            return "";
        }
        return dir.endsWith("/") ? dir : dir + "/";
    }
}