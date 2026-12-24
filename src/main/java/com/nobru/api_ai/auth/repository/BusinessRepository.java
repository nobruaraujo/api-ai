package com.nobru.api_ai.auth.repository;

import com.nobru.api_ai.auth.domain.Business;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BusinessRepository extends JpaRepository<Business, Long> {

    Optional<Business> findFirstByNameIgnoreCase(String name);

    Optional<Business> findFirstByOrderByIdAsc();
}
