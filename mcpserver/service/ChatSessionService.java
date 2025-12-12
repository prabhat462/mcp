package com.hackathon.mcpserver.service;

import com.hackathon.mcpserver.model.ChatMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class ChatSessionService {
    
    // In-memory session storage (can be replaced with Redis/database for production)
    private final Map<String, List<ChatMessage>> sessions = new ConcurrentHashMap<>();
    private static final int MAX_HISTORY_LENGTH = 20; // Keep last 20 messages per session
    private static final long SESSION_TIMEOUT_MS = 30 * 60 * 1000; // 30 minutes
    private final Map<String, Long> sessionTimestamps = new ConcurrentHashMap<>();
    
    /**
     * Get or create a session ID
     */
    public String getOrCreateSession(String sessionId) {
        if (sessionId == null || sessionId.isEmpty()) {
            sessionId = UUID.randomUUID().toString();
        }
        
        // Initialize session if it doesn't exist
        sessions.putIfAbsent(sessionId, new ArrayList<>());
        sessionTimestamps.put(sessionId, System.currentTimeMillis());
        
        return sessionId;
    }
    
    /**
     * Add a message to the session history
     */
    public void addMessage(String sessionId, String role, String content, String actionType) {
        if (sessionId == null || sessionId.isEmpty()) {
            return;
        }
        
        List<ChatMessage> history = sessions.get(sessionId);
        if (history == null) {
            history = new ArrayList<>();
            sessions.put(sessionId, history);
        }
        
        ChatMessage message = new ChatMessage(role, content, LocalDateTime.now(), actionType);
        history.add(message);
        
        // Keep only the last MAX_HISTORY_LENGTH messages
        if (history.size() > MAX_HISTORY_LENGTH) {
            history.remove(0);
        }
        
        sessionTimestamps.put(sessionId, System.currentTimeMillis());
    }
    
    /**
     * Get conversation history for a session
     */
    public List<ChatMessage> getHistory(String sessionId) {
        if (sessionId == null || sessionId.isEmpty()) {
            return new ArrayList<>();
        }
        
        List<ChatMessage> history = sessions.get(sessionId);
        return history != null ? new ArrayList<>(history) : new ArrayList<>();
    }
    
    /**
     * Get recent conversation context as a formatted string for LLM
     */
    public String getContextString(String sessionId, int maxMessages) {
        List<ChatMessage> history = getHistory(sessionId);
        if (history.isEmpty()) {
            return "";
        }
        
        // Get last N messages
        int startIndex = Math.max(0, history.size() - maxMessages);
        List<ChatMessage> recentMessages = history.subList(startIndex, history.size());
        
        StringBuilder context = new StringBuilder("Previous conversation:\n");
        for (ChatMessage msg : recentMessages) {
            context.append(String.format("%s: %s\n", 
                msg.getRole().equals("user") ? "User" : "Assistant", 
                msg.getContent()));
        }
        context.append("\n");
        
        return context.toString();
    }
    
    /**
     * Clear session history
     */
    public void clearSession(String sessionId) {
        sessions.remove(sessionId);
        sessionTimestamps.remove(sessionId);
    }
    
    /**
     * Clean up expired sessions
     */
    public void cleanupExpiredSessions() {
        long currentTime = System.currentTimeMillis();
        List<String> expiredSessions = new ArrayList<>();
        
        for (Map.Entry<String, Long> entry : sessionTimestamps.entrySet()) {
            if (currentTime - entry.getValue() > SESSION_TIMEOUT_MS) {
                expiredSessions.add(entry.getKey());
            }
        }
        
        for (String sessionId : expiredSessions) {
            clearSession(sessionId);
            log.debug("Cleaned up expired session: {}", sessionId);
        }
    }
}

