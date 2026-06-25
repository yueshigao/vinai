package io.vinai.domain.repository;

import io.vinai.domain.model.Wine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Repository
public interface WineRepository extends JpaRepository<Wine, UUID> {

    List<Wine> findByWineType(Wine.WineType wineType);

    @Query("SELECT w FROM Wine w WHERE w.region.name = :regionName")
    List<Wine> findByRegionName(@Param("regionName") String regionName);

    @Query("SELECT w FROM Wine w WHERE w.avgPriceUsd BETWEEN :minPrice AND :maxPrice")
    List<Wine> findByPriceRange(@Param("minPrice") BigDecimal minPrice, @Param("maxPrice") BigDecimal maxPrice);

    @Query("SELECT w FROM Wine w WHERE w.averageRating >= :minRating ORDER BY w.averageRating DESC")
    List<Wine> findByMinRating(@Param("minRating") BigDecimal minRating);

    @Query(value = "SELECT w.* FROM wines w WHERE w.name ILIKE '%' || :query || '%' OR w.producer ILIKE '%' || :query || '%'", nativeQuery = true)
    List<Wine> searchByNameOrProducer(@Param("query") String query);

    @Query("SELECT w FROM Wine w WHERE w.vintageYear = :year")
    List<Wine> findByVintage(@Param("year") Integer year);
}
