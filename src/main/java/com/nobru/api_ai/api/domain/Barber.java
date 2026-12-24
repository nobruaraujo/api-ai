package com.nobru.api_ai.api.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "barbers",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_barbers_business_name",
                columnNames = {"business_id", "name"}
        )
)
@Data
@NoArgsConstructor
public class Barber {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(example = "1")
    private Long id;

    @Schema(description = "Negócio dono do registro (vem do token)", example = "1")
    @Column(name = "business_id", nullable = false)
    private Long businessId;

    @Schema(example = "JOÃO")
    @Column(nullable = false)
    private String name;

    public Barber(Long businessId, String name) {
        this.businessId = businessId;
        this.name = name;
    }
}
