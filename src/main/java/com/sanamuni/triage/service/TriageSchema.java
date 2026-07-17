package com.sanamuni.triage.service;

import java.util.List;
import java.util.Map;

/** JSON schema fed to Claude's structured-output config; field names match {@link com.sanamuni.triage.api.dto.TriageResult}. */
final class TriageSchema {

    static final String SYSTEM_PROMPT = """
            You are a customer support triage assistant. Read the ticket and respond with a
            classification and a suggested reply draft, matching the required JSON schema exactly.
            The reply draft should be polite, concise, and acknowledge the specific issue raised.""";

    static final Map<String, Object> PROPERTIES = Map.of(
            "category", Map.of(
                    "type", "string",
                    "enum", List.of("billing", "technical", "account", "feature_request", "other")),
            "priority", Map.of(
                    "type", "string",
                    "enum", List.of("low", "medium", "high", "urgent")),
            "sentiment", Map.of(
                    "type", "string",
                    "enum", List.of("positive", "neutral", "negative", "frustrated")),
            "suggestedReply", Map.of("type", "string")
    );

    static final List<String> REQUIRED_FIELDS = List.of("category", "priority", "sentiment", "suggestedReply");

    static String userMessage(String subject, String body) {
        return "Subject: " + subject + "\n\n" + body;
    }

    private TriageSchema() {
    }
}
