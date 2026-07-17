package com.sanamuni.triage.api.dto;

public record TriageBatchResultItem(String ticketId, String status, TriageResult result, String errorMessage) {
}
