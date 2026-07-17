package com.sanamuni.triage.gateway;

public record BatchTicketResult(String customId, String status, String jsonText, String errorMessage) {
}
