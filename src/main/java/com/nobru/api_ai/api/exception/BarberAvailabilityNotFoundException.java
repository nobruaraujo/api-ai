package com.nobru.api_ai.api.exception;

import org.springframework.http.HttpStatus;

import java.time.LocalDate;

public class BarberAvailabilityNotFoundException extends DomainException {
    public BarberAvailabilityNotFoundException(Long id) {
        super(String.format("Disponibilidade não encontrada para o Barbeiro com ID %d", id), HttpStatus.NOT_FOUND);
    }

    public BarberAvailabilityNotFoundException(Long barberId, LocalDate date) {
        super(String.format("O barbeiro com ID %d não possui agenda em %s", barberId, date), HttpStatus.NOT_FOUND);
    }
}
