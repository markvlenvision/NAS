package com.mark.nas;

import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author zhanghanqing
 */

@RunWith(SpringRunner.class)
@SpringBootTest
@Slf4j
public class NasApplicationTests {


    private static final Pattern YEAR = Pattern.compile("(-|.)\\d{4}(_|.)");

    public static void main(String[] args) {
        String fileName = "01";
        String folderName = "The.Long.Night.EP01-12.2020.4K.HDR.WEB-DL.HEVC.DDP5.1-HQC";
        Matcher matcher = YEAR.matcher(fileName);


        if (matcher.find()){
            String year = matcher.group();

            String[] split = folderName.split(year);



        }

    }


}
