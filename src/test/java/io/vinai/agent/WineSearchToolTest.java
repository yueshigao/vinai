package io.vinai.agent;

import io.vinai.agent.tools.wine.WineSearchTool;
import io.vinai.domain.model.Region;
import io.vinai.domain.model.Wine;
import io.vinai.domain.repository.WineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WineSearchToolTest {

    @Mock
    private WineRepository wineRepository;

    private WineSearchTool wineSearchTool;

    @BeforeEach
    void setUp() {
        wineSearchTool = new WineSearchTool(wineRepository);
    }

    @Test
    @DisplayName("Returns wines filtered by region")
    void shouldSearchByRegion() {
        // Given
        Region bordeaux = new Region();
        bordeaux.setId(UUID.randomUUID());
        bordeaux.setName("Bordeaux");
        bordeaux.setCountry("France");

        Wine wine = new Wine();
        wine.setId(UUID.randomUUID());
        wine.setName("Château Margaux");
        wine.setProducer("Château Margaux");
        wine.setRegion(bordeaux);
        wine.setWineType(Wine.WineType.RED);
        wine.setVintageYear(2018);
        wine.setAverageRating(new BigDecimal("98"));
        wine.setAvgPriceUsd(new BigDecimal("850"));

        when(wineRepository.findByRegionName("Bordeaux")).thenReturn(List.of(wine));

        // When
        List<Map<String, Object>> results = wineSearchTool.searchWines("Bordeaux", null, null, null, null);

        // Then
        assertThat(results).hasSize(1);
        assertThat(results.get(0)).containsEntry("name", "Château Margaux");
        assertThat(results.get(0)).containsEntry("region", "Bordeaux");
        verify(wineRepository).findByRegionName("Bordeaux");
    }

    @Test
    @DisplayName("Filters wines by maximum price")
    void shouldFilterByMaxPrice() {
        // Given
        Region napa = new Region();
        napa.setId(UUID.randomUUID());
        napa.setName("Napa Valley");
        napa.setCountry("USA");

        Wine expensive = buildWine("Opus One", "Mondavi-Rothschild", napa, 950.0, 95.0);
        Wine affordable = buildWine("Stag's Leap Wine Cellars", "Stag's Leap", napa, 75.0, 91.0);

        when(wineRepository.findByRegionName("Napa Valley")).thenReturn(List.of(expensive, affordable));

        // When
        List<Map<String, Object>> results = wineSearchTool.searchWines("Napa Valley", null, null, 200.0, null);

        // Then
        assertThat(results).hasSize(1);
        assertThat(results.get(0)).containsEntry("name", "Stag's Leap Wine Cellars");
    }

    @Test
    @DisplayName("Returns empty list for unknown region")
    void shouldReturnEmptyForUnknownRegion() {
        when(wineRepository.findByRegionName("Atlantis")).thenReturn(List.of());

        List<Map<String, Object>> results = wineSearchTool.searchWines("Atlantis", null, null, null, null);

        assertThat(results).isEmpty();
    }

    private Wine buildWine(String name, String producer, Region region, double price, double rating) {
        Wine w = new Wine();
        w.setId(UUID.randomUUID());
        w.setName(name);
        w.setProducer(producer);
        w.setRegion(region);
        w.setWineType(Wine.WineType.RED);
        w.setAvgPriceUsd(BigDecimal.valueOf(price));
        w.setAverageRating(BigDecimal.valueOf(rating));
        return w;
    }
}
