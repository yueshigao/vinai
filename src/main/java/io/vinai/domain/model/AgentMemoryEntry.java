package io.vinai.domain.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "agent_memory")
@Data
@NoArgsConstructor
public class AgentMemoryEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MemoryType memoryType;

    @Column(nullable = false)
    private String key;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> value;

    private String context;

    @Column(precision = 3, scale = 2)
    private BigDecimal relevanceScore = BigDecimal.ONE;

    private Instant expiresAt;
    private Instant createdAt = Instant.now();
    private Instant accessedAt = Instant.now();

    public enum MemoryType {
        SHORT_TERM, LONG_TERM, SEMANTIC
    }
}
