package com.sanamuni.triage.gateway;

/** Wraps any failure from the underlying Anthropic SDK call, keeping SDK exception types out of the service layer. */
public class ClaudeGatewayException extends RuntimeException {
    public ClaudeGatewayException(String message, Throwable cause) {
        super(message, cause);
    }
}
