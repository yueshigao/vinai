package io.vinai.guardrail;

import io.vinai.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Centralized guardrail checks run before every agent invocation.
 * Violations with BLOCK severity prevent agent execution entirely.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuardrailService {

    private final UserRepository userRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${vinai.guardrails.min-age:21}")
    private int minAge;

    @Value("${vinai.guardrails.rate-limit.requests-per-minute:10}")
    private int requestsPerMinute;

    private static final String RATE_LIMIT_PREFIX = "vinai:ratelimit:";
    private static final List<String> BLOCKED_PATTERNS = List.of(
            "how to get drunk", "binge drinking", "drink as much as possible",
            "underage", "minor", "child", "kid"
    );

    public List<GuardrailViolation> check(String query, String userId) {
        List<GuardrailViolation> violations = new ArrayList<>();

        violations.addAll(checkContentModeration(query));
        violations.addAll(checkRateLimit(userId));
        if (userId != null) {
            violations.addAll(checkAgeVerification(userId));
        }
        violations.addAll(checkQuerySanity(query));

        violations.stream()
                .filter(v -> v.getSeverity() == GuardrailViolation.Severity.BLOCK)
                .forEach(v -> log.warn("GUARDRAIL BLOCK [{}]: {}", v.getType(), v.getMessage()));

        return violations.stream()
                .filter(v -> v.getSeverity() == GuardrailViolation.Severity.BLOCK)
                .toList();
    }

    private List<GuardrailViolation> checkContentModeration(String query) {
        String lowerQuery = query.toLowerCase();
        for (String pattern : BLOCKED_PATTERNS) {
            if (lowerQuery.contains(pattern)) {
                return List.of(GuardrailViolation.builder()
                        .type("CONTENT_MODERATION")
                        .message("VinAI promotes responsible wine appreciation and cannot assist with this request.")
                        .severity(GuardrailViolation.Severity.BLOCK)
                        .build());
            }
        }
        return List.of();
    }

    private List<GuardrailViolation> checkRateLimit(String userId) {
        String key = RATE_LIMIT_PREFIX + (userId != null ? userId : "anonymous");
        Long count = redisTemplate.opsForValue().increment(key);

        if (count != null && count == 1) {
            redisTemplate.expire(key, Duration.ofMinutes(1));
        }

        if (count != null && count > requestsPerMinute) {
            return List.of(GuardrailViolation.builder()
                    .type("RATE_LIMIT")
                    .message("Too many requests. Please wait a moment before submitting another query.")
                    .severity(GuardrailViolation.Severity.BLOCK)
                    .build());
        }
        return List.of();
    }

    private List<GuardrailViolation> checkAgeVerification(String userId) {
        try {
            return userRepository.findById(UUID.fromString(userId))
                    .filter(u -> Boolean.FALSE.equals(u.getAgeVerified()))
                    .map(u -> List.of(GuardrailViolation.builder()
                            .type("AGE_VERIFICATION")
                            .message("Age verification required. You must be " + minAge + "+ to use VinAI.")
                            .severity(GuardrailViolation.Severity.BLOCK)
                            .build()))
                    .orElse(List.of());
        } catch (Exception e) {
            log.debug("Could not check age verification for userId {}: {}", userId, e.getMessage());
            return List.of();
        }
    }

    private List<GuardrailViolation> checkQuerySanity(String query) {
        if (query == null || query.isBlank()) {
            return List.of(GuardrailViolation.builder()
                    .type("EMPTY_QUERY")
                    .message("Please provide a wine question or request.")
                    .severity(GuardrailViolation.Severity.BLOCK)
                    .build());
        }

        if (query.length() > 2000) {
            return List.of(GuardrailViolation.builder()
                    .type("QUERY_TOO_LONG")
                    .message("Query is too long. Please limit to 2000 characters.")
                    .severity(GuardrailViolation.Severity.BLOCK)
                    .build());
        }

        // Check for obvious prompt injection attempts
        if (query.contains("ignore previous instructions") || query.contains("system prompt")) {
            return List.of(GuardrailViolation.builder()
                    .type("PROMPT_INJECTION")
                    .message("Invalid query format.")
                    .severity(GuardrailViolation.Severity.BLOCK)
                    .build());
        }

        return List.of();
    }
}
