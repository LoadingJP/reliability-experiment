package com.jhabindra.research.eventconsumer;

import com.jhabindra.research.eventconsumer.config.EventConsumerProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableConfigurationProperties(EventConsumerProperties.class)
@EnableScheduling
public class EventConsumerApplication {
    public static void main(String[] args) {
        SpringApplication.run(EventConsumerApplication.class, args);
    }
}
