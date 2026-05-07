package com.lulu.market;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LuLuMarketApplication {

    public static void main(String[] args) {
        SpringApplication.run(LuLuMarketApplication.class, args);
    }
}
