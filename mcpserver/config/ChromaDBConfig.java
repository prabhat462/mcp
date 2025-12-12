package com.hackathon.mcpserver.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class ChromaDBConfig {

    @Value("${chromadb.host:localhost}")
    private String host;

    @Value("${chromadb.port:8000}")
    private int port;

    @Value("${chromadb.scheme:http}")
    private String scheme;

    @Bean
    public WebClient chromaDBClient() {
        String baseUrl = String.format("%s://%s:%d", scheme, host, port);
        return WebClient.builder()
            .baseUrl(baseUrl)
            .defaultHeader("Content-Type", "application/json")
            .build();
    }

    public String getBaseUrl() {
        return String.format("%s://%s:%d", scheme, host, port);
    }
}

