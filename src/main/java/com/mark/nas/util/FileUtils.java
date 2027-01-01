package com.mark.nas.util;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Objects;

/**
 * 文件操作工具类：提供视频后缀判断与 UTF-8 文本读写。
 *
 * @author markvlenvision
 */
@Slf4j
public final class FileUtils {

    public static final List<String> VIDEO_EXTENSIONS = List.of(".mp4", ".mkv", ".avi", ".rmvb", ".mov");

    private FileUtils() {
    }

    /**
     * 判断文件名是否为常见视频文件（忽略大小写）。
     */
    public static boolean isVideoFile(String fileName) {
        return extractVideoSuffix(fileName) != null;
    }

    /**
     * 提取文件名末尾的视频后缀（保留原大小写）；若无匹配则返回 {@code null}。
     */
    public static String extractVideoSuffix(String fileName) {
        if (fileName == null || fileName.isEmpty()) {
            return null;
        }
        int nameLen = fileName.length();
        for (String ext : VIDEO_EXTENSIONS) {
            int extLen = ext.length();
            if (nameLen >= extLen && fileName.regionMatches(true, nameLen - extLen, ext, 0, extLen)) {
                return fileName.substring(nameLen - extLen);
            }
        }
        return null;
    }

    /**
     * 按 UTF-8 读取完整文件内容（保留原有换行）。
     */
    public static String readFile(String filePath) throws IOException {
        Objects.requireNonNull(filePath, "filePath must not be null");
        Path path = Path.of(filePath);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    /**
     * 按 UTF-8 写入文件内容（默认覆盖已存在文件，自动创建父目录）。
     */
    public static Path writeFile(String filePath, String content) throws IOException {
        return writeFile(filePath, content, false);
    }

    /**
     * 按 UTF-8 写入文件内容，支持覆盖或追加，自动创建父目录。
     */
    public static Path writeFile(String filePath, String content, boolean append) throws IOException {
        Objects.requireNonNull(filePath, "filePath must not be null");
        Path path = Path.of(filePath);
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        OpenOption[] options = append
                ? new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND}
                : new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING};

        String payload = content == null ? "" : content;
        return Files.writeString(path, payload, StandardCharsets.UTF_8, options);
    }


    public static boolean isArchiveExtension(String ext) {
        return StrUtil.equalsAnyIgnoreCase(ext, "rar", "zip", "7z", "tar", "gz");
    }

    /**
     * - 解压归档文件，筛选最优单条字幕并移动到目标目录（自动清理临时解压目录）
     */
    public static Path extractBestSubtitleFromArchive(Path archivePath, Path targetDir, String videoBaseName, String webName) {
        Path tempExtractDir = targetDir.resolve(".sub_extract_" + System.currentTimeMillis());
        try {
            FileUtil.mkdir(tempExtractDir.toFile());
            String realType = detectArchiveTypeByMagicBytes(archivePath);

            if ("zip".equals(realType)) {
                cn.hutool.core.util.ZipUtil.unzip(
                        archivePath.toFile(),
                        tempExtractDir.toFile(),
                        java.nio.charset.Charset.forName("GBK")
                );
            } else if ("rar".equals(realType)) {
                extractRarArchive(archivePath, tempExtractDir);
            } else {
                extractWithCommand(tempExtractDir, "7z", "x", "-y",
                        "-o" + tempExtractDir.toAbsolutePath(),
                        archivePath.toAbsolutePath().toString());
            }

            // 递归扫描解压目录中的所有字幕文件
            List<java.io.File> subFiles = FileUtil.loopFiles(tempExtractDir.toFile(), file -> {
                String name = file.getName().toLowerCase();
                return !name.startsWith("._")
                        && (name.endsWith(".ass") || name.endsWith(".srt") || name.endsWith(".ssa"));
            });

            if (subFiles.isEmpty()) {
                throw new IllegalStateException("压缩包内未找到任何 .ass/.srt/.ssa 字幕文件: " + archivePath.getFileName());
            }

            // 按【双语/简中 > ASS/SSA > SRT】挑选最优的一条字幕
            java.io.File bestFile = null;
            int bestScore = -1;
            for (java.io.File f : subFiles) {
                int score = scoreExtractedSubtitle(f.getName());
                if (score > bestScore) {
                    bestScore = score;
                    bestFile = f;
                }
            }

            String subExt = "." + FileUtil.extName(bestFile);
            Path finalSubPath = targetDir.resolve(videoBaseName + "." + webName + subExt);
            FileUtil.copy(bestFile, finalSubPath.toFile(), true);
            return finalSubPath;
        } finally {
            FileUtil.del(tempExtractDir.toFile());
        }
    }


    /**
     * - 通过文件头魔法字节判断真实压缩格式（防止上传者把 zip 改名为 .rar）
     */
    private static String detectArchiveTypeByMagicBytes(Path filePath) {
        try (java.io.InputStream is = Files.newInputStream(filePath)) {
            byte[] header = new byte[6];
            int read = is.read(header);
            if (read >= 4) {
                // ZIP: 50 4B 03 04 ("PK\x03\x04")
                if (header[0] == 0x50 && header[1] == 0x4B && header[2] == 0x03 && header[3] == 0x04) {
                    return "zip";
                }
                // RAR4 / RAR5: 52 61 72 21 ("Rar!")
                if (header[0] == 0x52 && header[1] == 0x61 && header[2] == 0x72 && header[3] == 0x21) {
                    return "rar";
                }
            }
            if (read >= 6) {
                // 7z: 37 7A BC AF 27 1C
                if (header[0] == 0x37 && header[1] == 0x7A && header[2] == (byte) 0xBC
                        && header[3] == (byte) 0xAF && header[4] == 0x27 && header[5] == 0x1C) {
                    return "7z";
                }
            }
        } catch (java.io.IOException e) {
            log.warn("读取压缩包文件头失败，回退使用文件后缀判断: {}", filePath, e);
        }
        return FileUtil.extName(filePath.toFile()).toLowerCase();
    }

    /**
     * - 优先调用系统 unrar 解压（群晖 NAS 原生自带 unrar，完整支持 RAR5），失败时回退 7z
     */
    private static void extractRarArchive(Path archivePath, Path outputDir) {
        try {
            // 注意：unrar 的目标目录参数末尾必须带路径分隔符 '/'
            String destDir = outputDir.toAbsolutePath().toString();
            if (!destDir.endsWith(java.io.File.separator)) {
                destDir += java.io.File.separator;
            }
            extractWithCommand(outputDir, "unrar", "x", "-o+", "-y",
                    archivePath.toAbsolutePath().toString(), destDir);
        } catch (Exception e) {
            log.warn("unrar 解压失败，尝试回退使用 7z: {}", e.getMessage());
            extractWithCommand(outputDir, "7z", "x", "-y",
                    "-o" + outputDir.toAbsolutePath(),
                    archivePath.toAbsolutePath().toString());
        }
    }

    /**
     * - 通用外部解压命令执行器
     */
    private static void extractWithCommand(Path workDir, String... command) {
        try {
            Process process = new ProcessBuilder(command)
                    .directory(workDir.toFile())
                    .redirectErrorStream(true)
                    .start();

            String output = cn.hutool.core.io.IoUtil.readUtf8(process.getInputStream());
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new IllegalStateException(String.join(" ", command) + " 解压失败 (exitCode=" + exitCode + "): " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("解压进程被中断", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("执行解压命令失败: " + command[0], e);
        }
    }

    /**
     * - 调用系统 7z 命令解压 .rar / .7z 归档
     */
    private void extractWithSystem7z(Path archivePath, Path outputDir) {
        try {
            Process process = new ProcessBuilder(
                    "7z", "x", "-y",
                    "-o" + outputDir.toAbsolutePath(),
                    archivePath.toAbsolutePath().toString()
            ).redirectErrorStream(true).start();

            String output = cn.hutool.core.io.IoUtil.readUtf8(process.getInputStream());
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new IllegalStateException("7z 解压失败 (exitCode=" + exitCode + "): " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("解压进程被中断", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("调用 7z 解压失败，请确认系统已安装 7z/p7zip", e);
        }
    }

    /**
     * - 对解压出来的字幕文件名打分（语言优先级 + 格式优先级）
     */
    private static int scoreExtractedSubtitle(String fileName) {
        String lower = fileName.toLowerCase();
        int score = 0;

        // 语言权重
        if (StrUtil.containsAny(lower, "双语", "chs&eng","chseng", "chs.eng", "sc.en", "chs_eng", "简体&英文")) {
            score += 30;
        } else if (StrUtil.containsAny(lower, "简体", "chs", ".sc.", "_sc_")) {
            score += 20;
        } else if (StrUtil.containsAny(lower, "繁体", "cht", ".tc.", "_tc_")) {
            score += 10;
        }

        // 格式权重
        if (lower.endsWith(".ass") || lower.endsWith(".ssa")) {
            score += 3;
        } else if (lower.endsWith(".srt")) {
            score += 5;
        }
        return score;
    }

    public static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}