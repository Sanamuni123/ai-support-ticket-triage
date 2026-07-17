package com.sanamuni.triage.gateway;

import java.util.List;
import java.util.Map;

public record BatchTicketRequest(String customId, String systemPrompt, String userMessage,
                                  Map<String, Object> schemaProperties, List<String> requiredFields) {
}
