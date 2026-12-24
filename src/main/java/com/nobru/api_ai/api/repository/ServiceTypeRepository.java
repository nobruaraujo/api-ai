package com.nobru.api_ai.api.repository;

import com.nobru.api_ai.api.domain.ServiceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ServiceTypeRepository extends JpaRepository<ServiceType, Long> {

    Optional<ServiceType> findByIdAndBusinessId(Long id, Long businessId);

    List<ServiceType> findAllByBusinessIdOrderByNameAsc(Long businessId);

    List<ServiceType> findAllByBusinessIdAndIdIn(Long businessId, Collection<Long> ids);
}
