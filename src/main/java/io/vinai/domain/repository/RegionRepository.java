package io.vinai.domain.repository;

import io.vinai.domain.model.Region;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RegionRepository extends JpaRepository<Region, UUID> {
    Optional<Region> findByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCase(String name);
}
