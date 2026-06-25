package io.vinai.domain.repository;

import io.vinai.domain.model.TastingNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TastingNoteRepository extends JpaRepository<TastingNote, UUID> {
    List<TastingNote> findByWineId(UUID wineId);
    List<TastingNote> findByWineIdOrderByScoreDesc(UUID wineId);
    List<TastingNote> findBySource(String source);
}
