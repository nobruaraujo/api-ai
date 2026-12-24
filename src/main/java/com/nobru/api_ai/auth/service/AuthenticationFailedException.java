package com.nobru.api_ai.auth.service;

import com.nobru.api_ai.api.exception.DomainException;
import org.springframework.http.HttpStatus;

/**
 * Single, generic authentication failure. The message must stay identical for every
 * cause (unknown e-mail, wrong password, disabled user, invalid refresh) to avoid
 * leaking account existence.
 */
public class AuthenticationFailedException extends DomainException {

    public static final String GENERIC_MESSAGE = "Credenciais inválidas";

    public AuthenticationFailedException() {
        super(GENERIC_MESSAGE, HttpStatus.UNAUTHORIZED);
    }
}
