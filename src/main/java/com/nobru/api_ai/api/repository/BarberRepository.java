package com.nobru.api_ai.api.repository;

import com.nobru.api_ai.api.domain.Barber;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Every business query must be scoped by businessId. Plain findById/findAll are
 * intentionally unused by business flows so one tenant can never read another one.
 */
@Repository
public interface BarberRepository extends JpaRepository<Barber, Long> {

    boolean existsByBusinessIdAndName(Long businessId, String name);

    Optional<Barber> findByIdAndBusinessId(Long id, Long businessId);

    Optional<Barber> findByBusinessIdAndName(Long businessId, String name);

    List<Barber> findAllByBusinessIdOrderByNameAsc(Long businessId);
}
