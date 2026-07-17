package com.sanamuni.triage.gateway;

public record MessageBatchStatus(String batchId, String status, int processing, int succeeded,
                                  int errored, int canceled, int expired) {
}
