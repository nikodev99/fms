package org.gu.fms.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FmsApplication {
    static void main(String[] args) {
        SpringApplication.run(FmsApplication.class, args);
    }
}
