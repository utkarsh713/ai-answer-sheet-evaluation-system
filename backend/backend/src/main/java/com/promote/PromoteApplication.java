package com.promote;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PromoteApplication {
    public static void main(String[] args) {
        SpringApplication.run(PromoteApplication.class, args);
    }
}
