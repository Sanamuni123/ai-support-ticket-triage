package com.sanamuni.triage.api;

import com.sanamuni.triage.api.dto.BatchResultsResponse;
import com.sanamuni.triage.api.dto.BatchStatusResponse;
import com.sanamuni.triage.api.dto.BatchSubmitResponse;
import com.sanamuni.triage.api.dto.BatchTriageRequest;
import com.sanamuni.triage.api.dto.TriageRequest;
import com.sanamuni.triage.api.dto.TriageResult;
import com.sanamuni.triage.service.ClaudeTriageService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tickets")
public class TriageController {

    private final ClaudeTriageService service;

    public TriageController(ClaudeTriageService service) {
        this.service = service;
    }

    @PostMapping("/triage")
    public ResponseEntity<TriageResult> triage(@Valid @RequestBody TriageRequest request) {
        return ResponseEntity.ok(service.triageSingle(request.subject(), request.body()));
    }

    @PostMapping("/batch")
    public ResponseEntity<BatchSubmitResponse> submitBatch(@Valid @RequestBody BatchTriageRequest request) {
        String batchId = service.submitBatch(request.tickets());
        return ResponseEntity.accepted().body(new BatchSubmitResponse(batchId, request.tickets().size()));
    }

    @GetMapping("/batch/{batchId}/status")
    public ResponseEntity<BatchStatusResponse> status(@PathVariable String batchId) {
        return ResponseEntity.ok(service.getBatchStatus(batchId));
    }

    @GetMapping("/batch/{batchId}/results")
    public ResponseEntity<BatchResultsResponse> results(@PathVariable String batchId) {
        return ResponseEntity.ok(service.getBatchResultsIfReady(batchId));
    }
}
