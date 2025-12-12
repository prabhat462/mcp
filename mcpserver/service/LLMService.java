package com.hackathon.mcpserver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class LLMService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    @Value("${llm.api-url}")
    private String apiUrl;

    @Value("${llm.model}")
    private String model;

    @Value("${llm.timeout}")
    private int timeout;

    public LLMService() {
        this.webClient = WebClient.builder().build();
        this.objectMapper = new ObjectMapper();
    }

    public String generateResponse(String prompt) {
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", model);
            requestBody.put("prompt", prompt);
            requestBody.put("stream", false);

            String response = webClient.post()
                .uri(apiUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofMillis(timeout))
                .block();

            if (response != null) {
                JsonNode jsonNode = objectMapper.readTree(response);
                if (jsonNode.has("response")) {
                    return jsonNode.get("response").asText();
                }
            }

            return response != null ? response : "No response from LLM";
        } catch (Exception e) {
            log.error("Error calling LLM", e);
            throw new RuntimeException("Failed to generate LLM response", e);
        }
    }

    public String analyzeData(String data, String analysisPrompt) {
        String fullPrompt = String.format(
            "Analyze the following data:\n\n%s\n\n%s",
            data, analysisPrompt
        );
        return generateResponse(fullPrompt);
    }

    public String summarizeData(String data) {
        String prompt = String.format(
            "Summarize the following data concisely:\n\n%s",
            data
        );
        return generateResponse(prompt);
    }
}

