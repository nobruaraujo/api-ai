package com.nobru.api_ai.auth.controller;

import com.nobru.api_ai.api.docs.OpenApiConfig;
import com.nobru.api_ai.api.exception.ApiErrorResponse;
import com.nobru.api_ai.auth.dto.AuthenticationResponse;
import com.nobru.api_ai.auth.dto.LoginRequest;
import com.nobru.api_ai.auth.dto.MeResponse;
import com.nobru.api_ai.auth.service.AuthenticationService;
import com.nobru.api_ai.auth.web.AuthPrincipal;
import com.nobru.api_ai.auth.web.OriginGuard;
import com.nobru.api_ai.auth.web.RefreshCookieFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.nobru.api_ai.api.utils.URLMapping.ROOT_API_AUTH;

@RestController
@RequestMapping(ROOT_API_AUTH)
@RequiredArgsConstructor
@Tag(name = "Autenticação", description = "Login, renovação e encerramento de sessão")
public class AuthController {

    private static final String SET_COOKIE_DESCRIPTION =
            "`refresh_token=<opaco>; HttpOnly; Secure; SameSite=None; Path=/api/auth; Max-Age=2592000`";

    private final AuthenticationService authenticationService;
    private final RefreshCookieFactory refreshCookieFactory;
    private final OriginGuard originGuard;

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Login com e-mail e senha",
            description = "Devolve o access token (15 min) e grava o cookie HttpOnly de refresh. "
                    + "No navegador, use `credentials: 'include'` para o cookie ser aceito. "
                    + "Falha sempre com o mesmo `401`, exista o e-mail ou não.")
    @ApiResponse(responseCode = "200", description = "Autenticado",
            headers = @Header(name = HttpHeaders.SET_COOKIE, description = SET_COOKIE_DESCRIPTION))
    @ApiResponse(responseCode = "400", description = "E-mail ou senha ausentes", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Credenciais inválidas", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "429", description = "Mais de 5 tentativas por minuto a partir do mesmo IP (Nginx)", content = @Content)
    public ResponseEntity<AuthenticationResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthenticationService.AuthenticationResult result = authenticationService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.create(result.refreshToken()).toString())
                .body(result.response());
    }

    @PostMapping("/refresh")
    @SecurityRequirement(name = OpenApiConfig.REFRESH_COOKIE)
    @Operation(summary = "Renova o access token",
            description = "Usa o cookie de refresh, rotaciona-o (o anterior deixa de valer) e devolve um novo access token. "
                    + "Reutilizar um refresh já trocado revoga **todas** as sessões daquele login. "
                    + "O header `Origin`, quando presente, precisa estar na lista de origens permitidas.")
    @ApiResponse(responseCode = "200", description = "Novo token emitido",
            headers = @Header(name = HttpHeaders.SET_COOKIE, description = SET_COOKIE_DESCRIPTION))
    @ApiResponse(responseCode = "401", description = "Cookie ausente, expirado, revogado ou reutilizado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "Origin não permitida", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<AuthenticationResponse> refresh(HttpServletRequest request) {
        originGuard.verify(request);
        String rawToken = refreshCookieFactory.read(request).orElse(null);
        AuthenticationService.AuthenticationResult result = authenticationService.refresh(rawToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.create(result.refreshToken()).toString())
                .body(result.response());
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = OpenApiConfig.REFRESH_COOKIE)
    @Operation(summary = "Encerra a sessão",
            description = "Revoga o refresh apresentado e apaga o cookie. Responde `204` mesmo sem cookie. "
                    + "O access token em uso continua válido até expirar: descarte-o no cliente.")
    @ApiResponse(responseCode = "204", description = "Sessão encerrada",
            headers = @Header(name = HttpHeaders.SET_COOKIE, description = "`refresh_token=; Max-Age=0; Path=/api/auth`"))
    @ApiResponse(responseCode = "403", description = "Origin não permitida", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        originGuard.verify(request);
        refreshCookieFactory.read(request).ifPresent(authenticationService::logout);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.expire().toString())
                .build();
    }

    @GetMapping("/me")
    @Operation(summary = "Usuário, negócio e papel do token atual")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<MeResponse> me(AuthPrincipal principal) {
        return ResponseEntity.ok(authenticationService.me(principal));
    }
}
