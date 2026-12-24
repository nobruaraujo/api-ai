package com.nobru.api_ai.api.repository;

import com.nobru.api_ai.api.domain.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByIdAndBusinessId(Long id, Long businessId);

    List<Booking> findAllByBusinessId(Long businessId);
}
