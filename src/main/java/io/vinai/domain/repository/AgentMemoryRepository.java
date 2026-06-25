package io.vinai.domain.repository;

import io.vinai.domain.model.AgentMemoryEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AgentMemoryRepository extends JpaRepository<AgentMemoryEntry, UUID> {

    List<AgentMemoryEntry> findByUserIdAndMemoryTypeOrderByRelevanceScoreDesc(UUID userId, AgentMemoryEntry.MemoryType type);

    Optional<AgentMemoryEntry> findByUserIdAndKey(UUID userId, String key);

    @Query("SELECT m FROM AgentMemoryEntry m WHERE m.user.id = :userId AND m.memoryType = 'LONG_TERM' ORDER BY m.accessedAt DESC")
    List<AgentMemoryEntry> findLongTermMemories(@Param("userId") UUID userId);

    @Modifying
    @Query("DELETE FROM AgentMemoryEntry m WHERE m.expiresAt IS NOT NULL AND m.expiresAt < :now")
    int deleteExpiredMemories(@Param("now") Instant now);
}
