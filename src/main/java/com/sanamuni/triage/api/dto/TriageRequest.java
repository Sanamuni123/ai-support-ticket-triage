package com.sanamuni.triage.api.dto;

import jakarta.validation.constraints.NotBlank;

public record TriageRequest(
        @NotBlank String ticketId,
        @NotBlank String subject,
        @NotBlank String body
) {
}
