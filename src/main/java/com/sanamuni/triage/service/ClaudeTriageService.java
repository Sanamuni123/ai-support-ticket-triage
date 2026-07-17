package com.sanamuni.triage.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanamuni.triage.api.dto.BatchResultsResponse;
import com.sanamuni.triage.api.dto.BatchStatusResponse;
import com.sanamuni.triage.api.dto.TriageBatchResultItem;
import com.sanamuni.triage.api.dto.TriageRequest;
import com.sanamuni.triage.api.dto.TriageResult;
import com.sanamuni.triage.gateway.BatchTicketRequest;
import com.sanamuni.triage.gateway.BatchTicketResult;
import com.sanamuni.triage.gateway.ClaudeGateway;
import com.sanamuni.triage.gateway.MessageBatchStatus;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ClaudeTriageService {

    private static final String ENDED_STATUS = "ended";

    private final ClaudeGateway gateway;
    private final ObjectMapper objectMapper;

    public ClaudeTriageService(ClaudeGateway gateway, ObjectMapper objectMapper) {
        this.gateway = gateway;
        this.objectMapper = objectMapper;
    }

    public TriageResult triageSingle(String subject, String body) {
        String json = gateway.createStructuredJson(
                TriageSchema.SYSTEM_PROMPT,
                TriageSchema.userMessage(subject, body),
                TriageSchema.PROPERTIES,
                TriageSchema.REQUIRED_FIELDS);
        return parseTriageResult(json);
    }

    public String submitBatch(List<TriageRequest> tickets) {
        List<BatchTicketRequest> requests = tickets.stream()
                .map(ticket -> new BatchTicketRequest(
                        ticket.ticketId(),
                        TriageSchema.SYSTEM_PROMPT,
                        TriageSchema.userMessage(ticket.subject(), ticket.body()),
                        TriageSchema.PROPERTIES,
                        TriageSchema.REQUIRED_FIELDS))
                .toList();
        return gateway.submitBatch(requests);
    }

    public BatchStatusResponse getBatchStatus(String batchId) {
        MessageBatchStatus status = gateway.getBatchStatus(batchId);
        return new BatchStatusResponse(status.batchId(), status.status(), status.processing(),
                status.succeeded(), status.errored(), status.canceled(), status.expired());
    }

    public BatchResultsResponse getBatchResultsIfReady(String batchId) {
        MessageBatchStatus status = gateway.getBatchStatus(batchId);
        if (!ENDED_STATUS.equals(status.status())) {
            return new BatchResultsResponse(batchId, status.status(), List.of());
        }

        List<TriageBatchResultItem> items = gateway.getBatchResults(batchId).stream()
                .map(this::toResultItem)
                .toList();
        return new BatchResultsResponse(batchId, status.status(), items);
    }

    private TriageBatchResultItem toResultItem(BatchTicketResult raw) {
        if ("succeeded".equals(raw.status())) {
            return new TriageBatchResultItem(raw.customId(), raw.status(), parseTriageResult(raw.jsonText()), null);
        }
        return new TriageBatchResultItem(raw.customId(), raw.status(), null, raw.errorMessage());
    }

    private TriageResult parseTriageResult(String json) {
        try {
            return objectMapper.readValue(json, TriageResult.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Claude returned JSON that did not match the triage schema: " + json, e);
        }
    }
}
