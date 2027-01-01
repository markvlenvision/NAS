package com.mark.nas;

import com.mark.nas.entity.response.VideoInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoInfoTest {

    @Test
    @DisplayName("带括号年份的电影名不应重复括号，且能正确提取年份与标题")
    void shouldParseMovieWithParenthesizedYearWithoutDuplicateBrackets() {
        String fileName = "Shutter Island (2010) Bluray-1080p.mkv";

        VideoInfo info = new VideoInfo(fileName);

        assertAll(
                () -> assertTrue(info.getIsMovie()),
                () -> assertFalse(info.getIsTv()),
                () -> assertEquals("2010", info.getYear()),
                () -> assertEquals("Shutter Island", info.getTitle()),
                () -> assertEquals("Shutter Island (2010)", info.getFolderName()),
                () -> assertEquals("Shutter Island (2010) Bluray-1080p.mkv", info.getMovieName())
        );
    }

    @Test
    @DisplayName("发布组或版本尾缀带数字的电影不应被误判为剧集")
    void shouldNotMisclassifyMovieWithTrailingNumbersAsTv() {
        String fileName = "The.Odyssey.2026.2160p.IMAX.60fps.AI.RIFE.Remaster.DV.HDR10+.DTS-HD.MA.5.1.HEVC.V2-WoodrowsPoo69.mkv";

        VideoInfo info = new VideoInfo(fileName);

        assertAll(
                () -> assertTrue(info.getIsMovie()),
                () -> assertFalse(info.getIsTv()),
                () -> assertEquals("2026", info.getYear()),
                () -> assertEquals("The Odyssey", info.getTitle()),
                () -> assertEquals("The Odyssey (2026)", info.getFolderName()),
                () -> assertEquals("2160p", info.getResolution())
        );
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource({
            "'Blade.Runner.2049.2017.1080p.BluRay.x264-SPARKS.mkv', 'Blade Runner 2049', '2017', 'Blade Runner 2049 (2017)', 'Blade Runner 2049 (2017) BluRay-1080p.mkv'",
            "'Inception_2010_720p_WEB-DL.mp4', 'Inception', '2010', 'Inception (2010)', 'Inception (2010) WEBDL-720p.mp4'",
            "'Parasite [2019] 1080p.BluRay.mkv', 'Parasite', '2019', 'Parasite (2019)', 'Parasite (2019) BluRay-1080p.mkv'",
            "'Dune (2021) 1080p.mkv', 'Dune', '2021', 'Dune (2021)', 'Dune (2021).mkv'"
    })
    @DisplayName("常见电影命名格式解析验证")
    void shouldParseCommonMovieNamingFormats(
            String fileName,
            String expectedTitle,
            String expectedYear,
            String expectedFolderName,
            String expectedMovieName
    ) {
        VideoInfo info = new VideoInfo(fileName);

        assertAll(
                () -> assertTrue(info.getIsMovie()),
                () -> assertFalse(info.getIsTv()),
                () -> assertEquals(expectedTitle, info.getTitle()),
                () -> assertEquals(expectedYear, info.getYear()),
                () -> assertEquals(expectedFolderName, info.getFolderName()),
                () -> assertEquals(expectedMovieName, info.getMovieName())
        );
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource({
            "'Breaking.Bad.2008.S01E02.1080p.WEB-DL.mkv', 'Breaking Bad', '2008', 1, 2, 'Breaking Bad (2008)', 'Breaking Bad - S01E02 WEBDL-1080p.mkv'",
            "'The.Last.of.Us.S02E05.2160p.WEB-DL.mkv', 'The Last Of Us', '', 2, 5, 'The Last Of Us', 'The Last Of Us - S02E05 WEBDL-2160p.mkv'",
            "'庆余年.第一季.第03集.1080p.WEB-DL.mp4', '庆余年', '', 1, 3, '庆余年', '庆余年 - S01E03 WEBDL-1080p.mp4'",
            "'三体.2023.第2季.(06).1080p.mkv', '三体', '2023', 2, 6, '三体 (2023)', '三体 - S02E06.mkv'"
    })
    @DisplayName("常见中英文剧集命名解析验证")
    void shouldParseCommonTvNamingFormats(
            String fileName,
            String expectedTitle,
            String expectedYear,
            int expectedSeason,
            int expectedEpisode,
            String expectedFolderName,
            String expectedTvName
    ) {
        VideoInfo info = new VideoInfo(fileName);
        String normalizedYear = expectedYear.isEmpty() ? null : expectedYear;

        assertAll(
                () -> assertTrue(info.getIsTv()),
                () -> assertFalse(info.getIsMovie()),
                () -> assertEquals(expectedTitle, info.getTitle()),
                () -> assertEquals(normalizedYear, info.getYear()),
                () -> assertEquals(expectedSeason, info.getSeason()),
                () -> assertEquals(expectedEpisode, info.getEpisode()),
                () -> assertEquals(expectedFolderName, info.getFolderName()),
                () -> assertEquals(expectedTvName, info.getTvName())
        );
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource({
            "'Doctor.Who.2005.S00E01.1080p.BluRay.x264-SPARKS.mkv', 'Doctor Who', '2005', 0, 1, 'Doctor Who (2005)', 'Doctor Who - S00E01 BluRay-1080p.mkv'",
            "'大明王朝1566 第10集 1080p.mkv', '大明王朝1566', '', 1, 10, '大明王朝1566', '大明王朝1566 - S01E10.mkv'",
            "'武林外传.第十季.第12集.1080p.WEB-DL.mp4', '武林外传', '', 10, 12, '武林外传', '武林外传 - S10E12 WEBDL-1080p.mp4'",
            "'漫长的季节 S01E01 2160p.WEB-DL.mkv', '漫长的季节', '', 1, 1, '漫长的季节', '漫长的季节 - S01E01 WEBDL-2160p.mkv'",
            "'隐秘的角落 (11) 1080p.mkv', '隐秘的角落', '', 1, 11, '隐秘的角落', '隐秘的角落 - S01E11.mkv'"
    })
    @DisplayName("补充常见剧集命名（S00E01、第10集、全中文名等）解析验证")
    void shouldParseAdditionalTvNamingFormats(
            String fileName,
            String expectedTitle,
            String expectedYear,
            int expectedSeason,
            int expectedEpisode,
            String expectedFolderName,
            String expectedTvName
    ) {
        VideoInfo info = new VideoInfo(fileName);
        String normalizedYear = expectedYear.isEmpty() ? null : expectedYear;

        assertAll(
                () -> assertTrue(info.getIsTv()),
                () -> assertFalse(info.getIsMovie()),
                () -> assertEquals(expectedTitle, info.getTitle()),
                () -> assertEquals(normalizedYear, info.getYear()),
                () -> assertEquals(expectedSeason, info.getSeason()),
                () -> assertEquals(expectedEpisode, info.getEpisode()),
                () -> assertEquals(expectedFolderName, info.getFolderName()),
                () -> assertEquals(expectedTvName, info.getTvName())
        );
    }

    @Test
    @DisplayName("标题末尾已带同年份括号时不应重复拼接")
    void shouldNotDuplicateExistingYearInTitle() {
        VideoInfo info = new VideoInfo("Shutter Island (2010) Bluray-1080p.mkv");
        info.setTitle("Shutter Island (2010)");

        assertEquals("Shutter Island (2010)", info.getFolderName());
    }
}