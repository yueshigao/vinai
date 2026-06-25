package io.vinai.domain.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vintage_scores", uniqueConstraints = @UniqueConstraint(columnNames = {"region_id", "year"}))
@Data
@NoArgsConstructor
public class VintageScore {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "region_id", nullable = false)
    private Region region;

    @Column(nullable = false)
    private Integer year;

    private Integer overallScore;
    private Integer parkerScore;
    private Integer sucklingScore;
    private Integer decanterScore;
    private String qualityDescription;
    private Integer drinkingWindowStart;
    private Integer drinkingWindowEnd;
    private String weatherNotes;

    private Instant createdAt = Instant.now();
}
