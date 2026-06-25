package io.vinai.domain.repository;

import io.vinai.domain.model.ResearchSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ResearchSessionRepository extends JpaRepository<ResearchSession, UUID> {
    Optional<ResearchSession> findBySessionToken(String token);
    List<ResearchSession> findByUserIdOrderByStartedAtDesc(UUID userId);
    List<ResearchSession> findByStatus(ResearchSession.SessionStatus status);
}
