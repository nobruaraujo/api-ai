package com.nobru.api_ai.api.domain;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@NoArgsConstructor
@Getter
@Setter
public class ServiceType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(example = "1")
    private Long id;

    @Schema(description = "Negócio dono do registro (vem do token)", example = "1")
    @Column(name = "business_id", nullable = false)
    private Long businessId;

    @Schema(example = "Corte + barba")
    private String name;

    @Schema(example = "55.00")
    private BigDecimal price;

    public ServiceType(Long businessId, String name, BigDecimal price) {
        this.businessId = businessId;
        this.name = name;
        this.price = price;
    }
}