package com.sanamuni.triage.gateway;

import java.util.List;
import java.util.Map;

/**
 * Port over the Claude API. Every {@code com.anthropic.*} SDK type is confined to
 * {@link AnthropicClaudeGateway} so the business logic in the service layer can be
 * unit-tested against this interface alone, without mocking third-party SDK classes.
 */
public interface ClaudeGateway {

    /**
     * Sends a single structured-output request and returns the raw JSON text
     * Claude guarantees matches the given schema.
     */
    String createStructuredJson(String systemPrompt, String userMessage,
                                 Map<String, Object> schemaProperties, List<String> requiredFields);

    /** Submits one structured-output request per ticket as a single Message Batch; returns the batch id. */
    String submitBatch(List<BatchTicketRequest> requests);

    MessageBatchStatus getBatchStatus(String batchId);

    /** Only meaningful once {@link MessageBatchStatus#status()} is {@code "ended"}. */
    List<BatchTicketResult> getBatchResults(String batchId);
}
