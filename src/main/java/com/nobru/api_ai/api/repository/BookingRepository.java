package com.nobru.api_ai.api.repository;

import com.nobru.api_ai.api.domain.Booking;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByIdAndBusinessId(Long id, Long businessId);

    // Listing queries fetch the service type eagerly: the response maps it for every row.
    @EntityGraph(attributePaths = "serviceType")
    List<Booking> findAllByBusinessIdOrderByDateAscTimeAsc(Long businessId);

    @EntityGraph(attributePaths = "serviceType")
    List<Booking> findAllByBusinessIdAndDateOrderByTimeAsc(Long businessId, LocalDate date);

    @EntityGraph(attributePaths = "serviceType")
    List<Booking> findAllByBusinessIdAndBarberIdOrderByDateAscTimeAsc(Long businessId, Long barberId);

    @EntityGraph(attributePaths = "serviceType")
    List<Booking> findAllByBusinessIdAndBarberIdAndDateOrderByTimeAsc(Long businessId, Long barberId, LocalDate date);
}
