package com.sanamuni.triage.service;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClaudeTriageServiceTest {

    private ClaudeGateway gateway;
    private ClaudeTriageService service;

    @BeforeEach
    void setUp() {
        gateway = mock(ClaudeGateway.class);
        service = new ClaudeTriageService(gateway, new ObjectMapper());
    }

    @Test
    void triageSingleParsesGatewayJsonIntoTriageResult() {
        String json = """
                {"category":"billing","priority":"high","sentiment":"frustrated",
                 "suggestedReply":"Sorry about the double charge, we'll refund it today."}""";
        when(gateway.createStructuredJson(anyString(), anyString(), anyMap(), anyList())).thenReturn(json);

        TriageResult result = service.triageSingle("Double charged", "I was billed twice this month.");

        assertThat(result.category()).isEqualTo("billing");
        assertThat(result.priority()).isEqualTo("high");
        assertThat(result.sentiment()).isEqualTo("frustrated");
        assertThat(result.suggestedReply()).contains("refund");
    }

    @Test
    void triageSinglePassesSubjectAndBodyIntoUserMessage() {
        when(gateway.createStructuredJson(anyString(), anyString(), anyMap(), anyList()))
                .thenReturn("""
                        {"category":"other","priority":"low","sentiment":"neutral","suggestedReply":"Thanks!"}""");

        service.triageSingle("Login issue", "I can't log in.");

        ArgumentCaptor<String> userMessageCaptor = ArgumentCaptor.forClass(String.class);
        verify(gateway).createStructuredJson(anyString(), userMessageCaptor.capture(), anyMap(), anyList());
        assertThat(userMessageCaptor.getValue()).contains("Login issue").contains("I can't log in.");
    }

    @Test
    void submitBatchBuildsOneRequestPerTicketWithTicketIdAsCustomId() {
        when(gateway.submitBatch(anyList())).thenReturn("batch_123");

        List<TriageRequest> tickets = List.of(
                new TriageRequest("t1", "Refund", "Please refund my order"),
                new TriageRequest("t2", "Bug report", "The app crashes on login"));

        String batchId = service.submitBatch(tickets);

        assertThat(batchId).isEqualTo("batch_123");
        ArgumentCaptor<List<BatchTicketRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(gateway).submitBatch(captor.capture());
        List<BatchTicketRequest> requests = captor.getValue();
        assertThat(requests).hasSize(2);
        assertThat(requests.get(0).customId()).isEqualTo("t1");
        assertThat(requests.get(1).customId()).isEqualTo("t2");
        assertThat(requests.get(0).userMessage()).contains("Refund").contains("Please refund my order");
    }

    @Test
    void getBatchStatusMapsGatewayStatusToResponse() {
        when(gateway.getBatchStatus("batch_1"))
                .thenReturn(new MessageBatchStatus("batch_1", "in_progress", 3, 1, 0, 0, 0));

        BatchStatusResponse status = service.getBatchStatus("batch_1");

        assertThat(status.batchId()).isEqualTo("batch_1");
        assertThat(status.status()).isEqualTo("in_progress");
        assertThat(status.processing()).isEqualTo(3);
        assertThat(status.succeeded()).isEqualTo(1);
    }

    @Test
    void getBatchResultsIfReadyReturnsEmptyWithoutFetchingResultsWhenNotEnded() {
        when(gateway.getBatchStatus("batch_1"))
                .thenReturn(new MessageBatchStatus("batch_1", "in_progress", 2, 0, 0, 0, 0));

        BatchResultsResponse response = service.getBatchResultsIfReady("batch_1");

        assertThat(response.status()).isEqualTo("in_progress");
        assertThat(response.results()).isEmpty();
        verify(gateway, never()).getBatchResults(any());
    }

    @Test
    void getBatchResultsIfReadyParsesSucceededAndErroredItemsWhenEnded() {
        when(gateway.getBatchStatus("batch_1"))
                .thenReturn(new MessageBatchStatus("batch_1", "ended", 0, 1, 1, 0, 0));
        when(gateway.getBatchResults("batch_1")).thenReturn(List.of(
                new BatchTicketResult("t1", "succeeded",
                        """
                        {"category":"technical","priority":"medium","sentiment":"neutral","suggestedReply":"We're looking into it."}""",
                        null),
                new BatchTicketResult("t2", "errored", null, "overloaded_error")));

        BatchResultsResponse response = service.getBatchResultsIfReady("batch_1");

        assertThat(response.status()).isEqualTo("ended");
        assertThat(response.results()).hasSize(2);

        TriageBatchResultItem succeeded = response.results().get(0);
        assertThat(succeeded.ticketId()).isEqualTo("t1");
        assertThat(succeeded.status()).isEqualTo("succeeded");
        assertThat(succeeded.result().category()).isEqualTo("technical");
        assertThat(succeeded.errorMessage()).isNull();

        TriageBatchResultItem errored = response.results().get(1);
        assertThat(errored.ticketId()).isEqualTo("t2");
        assertThat(errored.status()).isEqualTo("errored");
        assertThat(errored.result()).isNull();
        assertThat(errored.errorMessage()).isEqualTo("overloaded_error");
    }
}
