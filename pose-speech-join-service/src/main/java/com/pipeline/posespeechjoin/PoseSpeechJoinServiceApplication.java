package com.pipeline.posespeechjoin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PoseSpeechJoinServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PoseSpeechJoinServiceApplication.class, args);
    }
}
