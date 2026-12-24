package com.nobru.api_ai.auth.repository;

import com.nobru.api_ai.auth.domain.Membership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MembershipRepository extends JpaRepository<Membership, Long> {

    List<Membership> findAllByUserIdOrderByIdAsc(Long userId);

    Optional<Membership> findByBusinessIdAndUserId(Long businessId, Long userId);
}
