package io.vinai.domain.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "agent_actions")
@Data
@NoArgsConstructor
public class AgentAction {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private ResearchSession session;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ActionType actionType;

    private String toolName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> toolInput;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> toolOutput;

    @Column(columnDefinition = "TEXT")
    private String reasoning;

    private Integer durationMs;
    private Boolean success = true;
    private String errorMessage;
    private Instant createdAt = Instant.now();

    public enum ActionType {
        PLAN, TOOL_CALL, REFLECT, SYNTHESIZE, CLARIFY
    }
}
