package com.nobru.api_ai.auth.web;

import com.nobru.api_ai.auth.domain.Role;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@Component
public class AuthPrincipalArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return AuthPrincipal.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter,
                                  ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest,
                                  WebDataBinderFactory binderFactory) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new InsufficientAuthenticationException("Autenticação obrigatória");
        }
        return fromJwt(jwtAuthentication.getToken());
    }

    public static AuthPrincipal fromJwt(Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        Object businessClaim = jwt.getClaim(JwtClaims.BUSINESS_ID);
        if (businessClaim == null) {
            throw new InsufficientAuthenticationException("Token sem escopo de negócio");
        }
        Long businessId = Long.valueOf(String.valueOf(businessClaim));
        Role role = Role.valueOf(String.valueOf(jwt.getClaim(JwtClaims.ROLE)));
        return new AuthPrincipal(userId, businessId, role);
    }
}
