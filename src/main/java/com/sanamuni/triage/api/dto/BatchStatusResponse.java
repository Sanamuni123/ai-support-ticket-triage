package com.sanamuni.triage.api.dto;

public record BatchStatusResponse(String batchId, String status, int processing, int succeeded,
                                   int errored, int canceled, int expired) {
}
