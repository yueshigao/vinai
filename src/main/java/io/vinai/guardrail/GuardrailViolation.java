package io.vinai.guardrail;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GuardrailViolation {
    private String type;
    private String message;
    private Severity severity;

    public enum Severity { WARN, BLOCK }
}
