package io.vinai.agent.memory;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.vinai.domain.model.AgentMemoryEntry;
import io.vinai.domain.repository.AgentMemoryRepository;
import io.vinai.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Manages both short-term (Redis, session-scoped) and long-term (PostgreSQL, user-scoped) agent memory.
 *
 * <p>Short-term: stored in Redis with TTL, keyed by sessionId. Used within a single research cycle.
 * Long-term: stored in PostgreSQL, persisted across sessions. Captures learned user preferences.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentMemoryService {

    private final AgentMemoryRepository memoryRepository;
    private final UserRepository userRepository;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String SHORT_TERM_PREFIX = "vinai:stm:";
    private static final Duration SHORT_TERM_TTL = Duration.ofHours(2);

    // ── Short-term memory (Redis) ──────────────────────────────────────────────

    public void saveShortTermMemory(String sessionId, String key, Object value) {
        String redisKey = SHORT_TERM_PREFIX + sessionId + ":" + key;
        redisTemplate.opsForValue().set(redisKey, value, SHORT_TERM_TTL);
        log.debug("Saved short-term memory: {}", redisKey);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getShortTermMemory(String sessionId) {
        String pattern = SHORT_TERM_PREFIX + sessionId + ":*";
        var keys = redisTemplate.keys(pattern);
        if (keys == null || keys.isEmpty()) return Map.of();

        Map<String, Object> memory = new HashMap<>();
        keys.forEach(k -> {
            Object val = redisTemplate.opsForValue().get(k);
            if (val != null) {
                String shortKey = k.substring((SHORT_TERM_PREFIX + sessionId + ":").length());
                memory.put(shortKey, val);
            }
        });
        return memory;
    }

    // ── Long-term memory (PostgreSQL) ──────────────────────────────────────────

    @Transactional
    public void saveLongTermMemory(String userId, String key, Map<String, Object> value, String context) {
        userRepository.findById(UUID.fromString(userId)).ifPresent(user -> {
            memoryRepository.findByUserIdAndKey(UUID.fromString(userId), key)
                    .ifPresentOrElse(
                            existing -> {
                                existing.setValue(value);
                                existing.setContext(context);
                                existing.setAccessedAt(Instant.now());
                                memoryRepository.save(existing);
                            },
                            () -> {
                                AgentMemoryEntry entry = new AgentMemoryEntry();
                                entry.setUser(user);
                                entry.setMemoryType(AgentMemoryEntry.MemoryType.LONG_TERM);
                                entry.setKey(key);
                                entry.setValue(value);
                                entry.setContext(context);
                                memoryRepository.save(entry);
                            }
                    );
            log.debug("Saved long-term memory for user {}: {}", userId, key);
        });
    }

    @Transactional(readOnly = true)
    public Map<String, Object> loadLongTermMemory(String userId) {
        try {
            var entries = memoryRepository.findLongTermMemories(UUID.fromString(userId));
            Map<String, Object> memory = new HashMap<>();
            entries.forEach(e -> memory.put(e.getKey(), e.getValue()));
            return memory;
        } catch (Exception e) {
            log.warn("Failed to load long-term memory for user {}: {}", userId, e.getMessage());
            return Map.of();
        }
    }

    @Transactional
    public void learnUserPreference(String userId, String preferenceType, Object preferenceValue) {
        Map<String, Object> pref = Map.of(
                "value", preferenceValue,
                "learnedAt", Instant.now().toString()
        );
        saveLongTermMemory(userId, "pref:" + preferenceType, pref, "Learned from interaction");
    }

    @Transactional
    public void recordWineRejection(String userId, String wineName, String reason) {
        saveLongTermMemory(userId, "rejected:" + wineName.toLowerCase().replace(" ", "_"),
                Map.of("wine", wineName, "reason", reason, "timestamp", Instant.now().toString()),
                "User rejected this wine");
    }

    // Periodically clean up expired memories
    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupExpiredMemories() {
        int deleted = memoryRepository.deleteExpiredMemories(Instant.now());
        log.info("Cleaned up {} expired memory entries", deleted);
    }
}
