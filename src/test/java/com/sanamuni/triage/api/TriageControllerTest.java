package com.sanamuni.triage.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanamuni.triage.api.dto.BatchResultsResponse;
import com.sanamuni.triage.api.dto.BatchStatusResponse;
import com.sanamuni.triage.api.dto.BatchTriageRequest;
import com.sanamuni.triage.api.dto.TriageRequest;
import com.sanamuni.triage.api.dto.TriageResult;
import com.sanamuni.triage.gateway.ClaudeGatewayException;
import com.sanamuni.triage.service.ClaudeTriageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TriageController.class)
class TriageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ClaudeTriageService service;

    @Test
    void triageReturnsClassificationFromService() throws Exception {
        when(service.triageSingle(anyString(), anyString()))
                .thenReturn(new TriageResult("billing", "high", "frustrated", "We'll fix this right away."));

        mockMvc.perform(post("/api/v1/tickets/triage")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new TriageRequest("t1", "Overcharged", "You charged me twice"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("billing"))
                .andExpect(jsonPath("$.priority").value("high"));
    }

    @Test
    void triageRejectsBlankFieldsWithBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/tickets/triage")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new TriageRequest("", "", ""))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void submitBatchReturnsAcceptedWithBatchId() throws Exception {
        when(service.submitBatch(anyList())).thenReturn("batch_abc");

        BatchTriageRequest request = new BatchTriageRequest(List.of(
                new TriageRequest("t1", "Refund", "Please refund my order")));

        mockMvc.perform(post("/api/v1/tickets/batch")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.batchId").value("batch_abc"))
                .andExpect(jsonPath("$.ticketCount").value(1));
    }

    @Test
    void batchStatusReturnsCurrentCounts() throws Exception {
        when(service.getBatchStatus("batch_abc"))
                .thenReturn(new BatchStatusResponse("batch_abc", "in_progress", 2, 1, 0, 0, 0));

        mockMvc.perform(get("/api/v1/tickets/batch/batch_abc/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("in_progress"))
                .andExpect(jsonPath("$.processing").value(2));
    }

    @Test
    void batchResultsReturnsEmptyListWhenNotEnded() throws Exception {
        when(service.getBatchResultsIfReady("batch_abc"))
                .thenReturn(new BatchResultsResponse("batch_abc", "in_progress", List.of()));

        mockMvc.perform(get("/api/v1/tickets/batch/batch_abc/results"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("in_progress"))
                .andExpect(jsonPath("$.results").isEmpty());
    }

    @Test
    void gatewayFailureIsMappedToBadGateway() throws Exception {
        when(service.triageSingle(anyString(), anyString()))
                .thenThrow(new ClaudeGatewayException("boom", new RuntimeException("upstream failure")));

        mockMvc.perform(post("/api/v1/tickets/triage")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new TriageRequest("t1", "Subject", "Body"))))
                .andExpect(status().isBadGateway());
    }
}
