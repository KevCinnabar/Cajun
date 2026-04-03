package com.example.cajun.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({TerminalChatProperties.class, AttributeDiagnosisProperties.class})
public class ClientChatConfig {
}

