package io.vinai.domain.repository;

import io.vinai.domain.model.VintageScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VintageScoreRepository extends JpaRepository<VintageScore, UUID> {

    @Query("SELECT v FROM VintageScore v WHERE v.region.name = :regionName AND v.year = :year")
    Optional<VintageScore> findByRegionNameAndYear(@Param("regionName") String regionName, @Param("year") Integer year);

    @Query("SELECT v FROM VintageScore v WHERE v.region.name = :regionName ORDER BY v.year DESC")
    List<VintageScore> findByRegionNameOrderByYearDesc(@Param("regionName") String regionName);

    @Query("SELECT v FROM VintageScore v WHERE v.overallScore >= :minScore ORDER BY v.overallScore DESC")
    List<VintageScore> findExceptionalVintages(@Param("minScore") Integer minScore);
}
