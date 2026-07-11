package com.jhabindra.research.fraudservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FraudModeProperties.class)
public class FraudServiceConfiguration {
}
