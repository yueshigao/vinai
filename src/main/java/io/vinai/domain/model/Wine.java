package io.vinai.domain.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "wines")
@Data
@NoArgsConstructor
public class Wine {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String producer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "region_id")
    private Region region;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "uuid[]")
    private List<UUID> grapeVarietyIds;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private WineType wineType;

    private Integer vintageYear;
    private BigDecimal alcoholPercentage;
    private String description;
    private String labelImageUrl;
    private String vivinoId;

    @Column(precision = 3, scale = 1)
    private BigDecimal averageRating;

    private Integer numRatings = 0;

    @Column(precision = 10, scale = 2)
    private BigDecimal avgPriceUsd;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    public enum WineType {
        RED, WHITE, ROSE, SPARKLING, DESSERT, FORTIFIED
    }
}
