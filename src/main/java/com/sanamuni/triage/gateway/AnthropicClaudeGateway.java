package com.sanamuni.triage.gateway;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.batches.BatchCreateParams;
import com.anthropic.models.messages.batches.BatchResultsParams;
import com.anthropic.models.messages.batches.MessageBatch;
import com.anthropic.models.messages.batches.MessageBatchIndividualResponse;
import com.anthropic.core.http.StreamResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class AnthropicClaudeGateway implements ClaudeGateway {

    private static final long MAX_TOKENS = 1024L;

    private final AnthropicClient client;
    private final String model;

    public AnthropicClaudeGateway(AnthropicClient client, @Value("${claude.model}") String model) {
        this.client = client;
        this.model = model;
    }

    @Override
    public String createStructuredJson(String systemPrompt, String userMessage,
                                        Map<String, Object> schemaProperties, List<String> requiredFields) {
        try {
            OutputConfig outputConfig = buildOutputConfig(schemaProperties, requiredFields);
            MessageCreateParams params = MessageCreateParams.builder()
                    .model(model)
                    .maxTokens(MAX_TOKENS)
                    .system(systemPrompt)
                    .outputConfig(outputConfig)
                    .addUserMessage(userMessage)
                    .build();

            Message response = client.messages().create(params);
            return extractText(response);
        } catch (AnthropicException e) {
            throw new ClaudeGatewayException("Claude structured-output request failed", e);
        }
    }

    @Override
    public String submitBatch(List<BatchTicketRequest> requests) {
        try {
            BatchCreateParams.Builder batchBuilder = BatchCreateParams.builder();
            for (BatchTicketRequest req : requests) {
                OutputConfig outputConfig = buildOutputConfig(req.schemaProperties(), req.requiredFields());

                BatchCreateParams.Request.Params params = BatchCreateParams.Request.Params.builder()
                        .model(model)
                        .maxTokens(MAX_TOKENS)
                        .system(req.systemPrompt())
                        .outputConfig(outputConfig)
                        .addUserMessage(req.userMessage())
                        .build();

                batchBuilder.addRequest(BatchCreateParams.Request.builder()
                        .customId(req.customId())
                        .params(params)
                        .build());
            }

            MessageBatch batch = client.messages().batches().create(batchBuilder.build());
            return batch.id();
        } catch (AnthropicException e) {
            throw new ClaudeGatewayException("Claude batch submission failed", e);
        }
    }

    @Override
    public MessageBatchStatus getBatchStatus(String batchId) {
        try {
            MessageBatch batch = client.messages().batches().retrieve(batchId);
            var counts = batch.requestCounts();
            return new MessageBatchStatus(
                    batch.id(),
                    batch.processingStatus().toString(),
                    (int) counts.processing(),
                    (int) counts.succeeded(),
                    (int) counts.errored(),
                    (int) counts.canceled(),
                    (int) counts.expired());
        } catch (AnthropicException e) {
            throw new ClaudeGatewayException("Claude batch status lookup failed", e);
        }
    }

    @Override
    public List<BatchTicketResult> getBatchResults(String batchId) {
        List<BatchTicketResult> results = new ArrayList<>();
        try (StreamResponse<MessageBatchIndividualResponse> stream = client.messages().batches()
                .resultsStreaming(BatchResultsParams.builder().messageBatchId(batchId).build())) {
            stream.stream().forEach(item -> results.add(mapResult(item)));
        } catch (AnthropicException e) {
            throw new ClaudeGatewayException("Claude batch results retrieval failed", e);
        }
        return results;
    }

    private BatchTicketResult mapResult(MessageBatchIndividualResponse item) {
        var result = item.result();
        if (result.isSucceeded()) {
            String json = extractText(result.asSucceeded().message());
            return new BatchTicketResult(item.customId(), "succeeded", json, null);
        }
        if (result.isErrored()) {
            String errorMessage = result.asErrored().error().error().toString();
            return new BatchTicketResult(item.customId(), "errored", null, errorMessage);
        }
        if (result.isCanceled()) {
            return new BatchTicketResult(item.customId(), "canceled", null, null);
        }
        return new BatchTicketResult(item.customId(), "expired", null, null);
    }

    private String extractText(Message message) {
        return message.content().stream()
                .flatMap(block -> block.text().stream())
                .findFirst()
                .map(TextBlock::text)
                .orElseThrow(() -> new IllegalStateException("No text content in Claude response"));
    }

    private OutputConfig buildOutputConfig(Map<String, Object> schemaProperties, List<String> requiredFields) {
        JsonOutputFormat.Schema schema = JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(schemaProperties))
                .putAdditionalProperty("required", JsonValue.from(requiredFields))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build();

        return OutputConfig.builder()
                .format(JsonOutputFormat.builder().schema(schema).build())
                .build();
    }
}
