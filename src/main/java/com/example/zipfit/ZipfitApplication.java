package com.example.zipfit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan // @ConfigurationProperties 붙은 설정 클래스(JwtProperties 등)를 찾아서 등록
public class ZipfitApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZipfitApplication.class, args);
    }

}
