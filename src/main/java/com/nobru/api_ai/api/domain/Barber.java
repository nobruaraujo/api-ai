package com.nobru.api_ai.api.domain;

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
    private Long id;

    @Column(name = "business_id", nullable = false)
    private Long businessId;

    @Column(nullable = false)
    private String name;

    public Barber(Long businessId, String name) {
        this.businessId = businessId;
        this.name = name;
    }
}
