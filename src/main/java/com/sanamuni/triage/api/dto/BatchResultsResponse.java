package com.sanamuni.triage.api.dto;

import java.util.List;

public record BatchResultsResponse(String batchId, String status, List<TriageBatchResultItem> results) {
}
