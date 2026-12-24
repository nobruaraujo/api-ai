package com.nobru.api_ai.api.service;

import com.nobru.api_ai.api.domain.Barber;
import com.nobru.api_ai.api.domain.dto.CreateBarberRequest;
import com.nobru.api_ai.api.exception.EntityAlreadyExistsException;
import com.nobru.api_ai.api.exception.BarberNotFoundException;
import com.nobru.api_ai.api.repository.BarberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BarberService {

    private final BarberRepository barberRepository;

    public Barber createBarber(Long businessId, CreateBarberRequest request) {
        String name = request.name().toUpperCase();
        log.info("Creating barber for business {}", businessId);

        if (barberRepository.existsByBusinessIdAndName(businessId, name)) {
            log.error("Barber with name {} already exists for business {}.", name, businessId);
            throw new EntityAlreadyExistsException(String.format("Barber with name %s already exists.", name));
        }

        return barberRepository.save(new Barber(businessId, name));
    }

    public Barber getBarberById(Long businessId, Long id) {
        log.info("Retrieving barber {} for business {}", id, businessId);
        return barberRepository.findByIdAndBusinessId(id, businessId)
                .orElseThrow(() -> new BarberNotFoundException(id));
    }

    public List<Barber> getAllBarbers(Long businessId) {
        return barberRepository.findAllByBusinessIdOrderByNameAsc(businessId);
    }

    public Barber getBarberByName(Long businessId, String name) {
        return barberRepository.findByBusinessIdAndName(businessId, name)
                .orElseThrow(() -> new BarberNotFoundException(name));
    }
}
