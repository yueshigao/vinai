package io.vinai.domain.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "grape_varieties")
@Data
@NoArgsConstructor
public class GrapeVariety {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String name;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> synonyms;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private WineColor color;

    private String originCountry;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> flavorProfile;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> typicalAromas;

    private String body;
    private String tanninLevel;
    private String acidityLevel;

    public enum WineColor {
        RED, WHITE, ROSE, ORANGE
    }
}
