package com.sanamuni.triage.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchTriageRequest(
        @NotEmpty @Valid List<TriageRequest> tickets
) {
}
