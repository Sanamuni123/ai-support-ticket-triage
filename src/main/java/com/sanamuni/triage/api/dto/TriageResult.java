package com.sanamuni.triage.api.dto;

/** Mirrors the JSON schema handed to Claude's structured-output config in {@link com.sanamuni.triage.service.TriageSchema}. */
public record TriageResult(
        String category,
        String priority,
        String sentiment,
        String suggestedReply
) {
}
