# NAS 影视媒体库自动刮削与整理工具
基于 **Spring Boot 3** 开发的轻量级 NAS 媒体文件自动化整理服务。支持对下载/监控目录中的电影和剧集文件进行智能文件名解析、结合 **TMDB (The Movie Database)** 匹配中英文标准片名与年份，并自动完成规范化重命名、目录归档及权限设置。

程序每20整秒读取一次cpu使用率，当cpu使用率超过设定的阈值（下载时cpu会飙升），触发读取设定的目录。

---

## 核心功能

* **智能文件名解析（电影 & 剧集）**
    * 自动识别电影与电视剧（支持 `S01E01`、`EP01`、`E01`、`第X季`、`第X集` 等常见中英文命名格式）。
    * 自动提取**分辨率**（`2160p`/`4K`、`1080p`、`720p` 等）、**版本来源**（`BluRay`、`Remux`、`WEB-DL`、`WEBRip` 等）、**视频/音频编码**及**发布组**标签。
* **TMDB 元数据匹配**
    * 调用 TMDB API 检索影视作品信息，自动补全标准**中文/英文片名**与**发行年份**。
* **自动化归档与规范重命名**
    * **电影**：按 `片名 (年份)/片名 (年份) [版本-分辨率].后缀` 结构归档，兼容 Plex / Emby / Jellyfin 媒体库刮削规范。
    * **剧集**：按 `剧名/Season X/剧名 - SxxExx [版本-分辨率].后缀` 结构自动创建季目录并归档。
    * 归档后自动设置目标文件权限，确保媒体服务器正常读取。
* **多环境配置与脚本化运维**
    * 内置测试（`sys.test.conf`）与生产（`sys.prod.conf`）配置文件，提供一键启动与停止脚本。
* **自动下载字幕**
  * 在指定目录下载完成后，触发自动下载字幕。
---
## 自动整理效果
可被`Jellyfin`刮削
```text

├── 影片/
│   ├── 电影/
│   │   ├── 奥德赛 (2026)/
│   │   │   ├── The Odyssey (2026) BluRay-2160p.ass
│   │   │   └── The Odyssey (2026) BluRay-2160p.mkv
│   │   └── 诺曼底72小时 (2026)/
│   │       ├── Pressure (2026) Remux-2160p.ass
│   │       └── Pressure (2026) Remux-2160p.mkv
│   └── 剧集/
│       ├── 权力的游戏 (2011)/
│       │   ├── Season 01/
│       │   │   ├── Game of Thrones - S01E01 WEB-DL-2160p.mkv
│       │   │   └── Game of Thrones - S01E02 WEB-DL-2160p.mkv
│       │   └── Season 08/
│       │       └── Game of Thrones - S08E05 Remux-2160p.mkv
│       └── 大江大河 (2018)/
│           └── Season 01/
│               └── 大江大河 - S01E01 WEB-DL-1080p.mkv
```

---


## 目录结构

```text
├── NAS/
│   ├── logs（运行日志，自动生成）
│   ├── sys.prod.conf
│   └── NAS.jar
├── start_jar.sh
└── stop_jar.sh
```

## 配置
* 上传文件到你的nas中（如：`/volume1/Service`），并记住下面要用到
  * ![img.png](img.png)

* 修改start_jar.sh、stop_jar.sh
  * 将文件中的`server_path="/volume1/Service/NAS/"`改成你的

* 配置开机启动 
  * 控制面板->计划任务->新增->触发的任务->用户定义的脚本
  * ![img_1.png](img_1.png)
  * ![img_2.png](img_2.png)

* 配置关机事件
  * 如上配置关机触发关闭事件
  * 用户定义的脚本,填写你的脚本位置：`/volume1/Service/stop_jar.sh`
* 勾选启动
  * ![img_3.png](img_3.png)
* 修改配置文件
  * 打开`/volume1/Service/NAS/sys.prod.conf`
  * 【必须】`cpuUsageValue` cpu使用率阈值：`0.05` 即5%
  * 【必须】`downloadDir` 你的下载目录：`/media_test/下载`
  * 【必须】`tvDir` 你的剧集存放目录：`/media_test/剧集`
  * 【必须】`movieDir` 你的电影存放目录：`/media_test/电影`
  * 【必须】`deleteText` 下载的影片文件名要删除的文字（这个不动，我22年写的狗屎代码，不影响使用，以后再优化）
  * 【必须】`tmdb.token`为`https://www.themoviedb.org/settings/api` 中的`API 读访问令牌`,需要自行申请（免费）
  * 以下暂未实现,可暂不配置
  * 【选填】`openSubtitles`
  * 【选填】`openSubtitles.apiKey`为`https://www.opensubtitles.com/zh-CN/consumers` 中的`API key`,需要自行申请（免费）
  * 【选填】`openSubtitles.username&password`为你的登陆用户名密码



# 注意
  ## 1、启动成功会在 NSA.jar 同级目录下生成logs文件夹，可查看info.log日志是否输出：`Application Start Successfully`
  ## 2、若遇启动失败，可在[start_jar.sh](start_jar.sh)、[stop_jar.sh](stop_jar.sh)中增加JDK环境变量
  ## 3、JDK版本不低于17

---

## Stargazers over time
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=markvlenvision/NAS&type=date&theme=dark&legend=top-left" />
  <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=markvlenvision/NAS&type=date&legend=top-left" />
  <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=markvlenvision/NAS&type=date&legend=top-left" />
</picture>