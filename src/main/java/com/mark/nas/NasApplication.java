package com.mark.nas;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @author zhanghanqing
 */
@SpringBootApplication
@Slf4j
@EnableScheduling
public class NasApplication{

    public static void main(String[] args) {
        SpringApplication.run(NasApplication.class, args);
        log.info("Application Start Successfully");
    }

//    @Override
//    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
//        return application.sources(NasApplication.class);
//    }

}
