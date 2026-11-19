package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.MvcRequestMatcher;
import org.springframework.web.servlet.handler.HandlerMappingIntrospector;

@Configuration
public class SecurityConfiguration {
    @Bean
    SecurityFilterChain security(HttpSecurity http, ApiResponseAdapter adapter, ObjectMapper json,
            Environment environment, HandlerMappingIntrospector introspector) throws Exception {
        var mvc = new MvcRequestMatcher.Builder(introspector);
        http.csrf(csrf -> csrf.disable()).sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        http.authorizeHttpRequests(auth -> {
            auth.dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC, jakarta.servlet.DispatcherType.ERROR).permitAll();
            if (environment.acceptsProfiles(org.springframework.core.env.Profiles.of("dev")))
                auth.requestMatchers(mvc.pattern(HttpMethod.POST, "/api/tools/haksapick/dev/guest-sessions")).permitAll();
            auth.requestMatchers(mvc.pattern("/api/tools/haksapick/internal/**")).hasAuthority("SCOPE_notice:notify");
            auth.anyRequest().authenticated();
        });
        var entry = (org.springframework.security.web.AuthenticationEntryPoint) (request, response, failure) ->
            write(response, 401, adapter.error("UNAUTHORIZED", "A valid Bearer token is required."), json);
        var denied = (org.springframework.security.web.access.AccessDeniedHandler) (request, response, failure) ->
            write(response, 403, adapter.error("FORBIDDEN", "Access is denied."), json);
        http.exceptionHandling(errors -> errors.authenticationEntryPoint(entry).accessDeniedHandler(denied));
        http.oauth2ResourceServer(resource -> resource.jwt(jwt -> {}).authenticationEntryPoint(entry).accessDeniedHandler(denied));
        http.headers(headers -> headers.cacheControl(cache -> {}));
        return http.build();
    }
    @Bean
    org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer firewallErrors(
            ApiResponseAdapter adapter, ObjectMapper json) {
        return web -> web.requestRejectedHandler((request, response, failure) ->
            write(response, 400, adapter.error("INVALID_REQUEST", "The request is invalid."), json));
    }
    private void write(HttpServletResponse response, int status, Object body, ObjectMapper json) throws IOException {
        response.setStatus(status); response.setContentType("application/json");
        json.writeValue(response.getOutputStream(), body);
    }
    static NimbusJwtDecoder validate(NimbusJwtDecoder decoder, String issuer, String audience) {
        JwtTimestampValidator timestamp = new JwtTimestampValidator(Duration.ZERO);
        OAuth2TokenValidator<Jwt> identity = token -> {
            if (token.getSubject() == null || token.getSubject().isBlank() || token.getExpiresAt() == null
                    || token.getAudience() == null || !token.getAudience().contains(audience))
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid token identity or audience", null));
            return OAuth2TokenValidatorResult.success();
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamp, new JwtIssuerValidator(issuer), identity));
        return decoder;
    }
    @Configuration
    @Profile("dev")
    static class Development {
        @Bean RSAKey localSigningKey() throws NoSuchAlgorithmException {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey((RSAPrivateKey) pair.getPrivate())
                .keyID(java.util.UUID.randomUUID().toString()).build();
        }
        @Bean JwtEncoder localEncoder(RSAKey key) {
            return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        }
        @Bean JwtDecoder localDecoder(RSAKey key, @Value("${app.jwt.issuer}") String issuer,
                @Value("${app.jwt.audience}") String audience) throws com.nimbusds.jose.JOSEException {
            return validate(NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build(), issuer, audience);
        }
    }
    @Configuration
    @Profile("!dev")
    static class Production {
        @Bean JwtDecoder platformDecoder(Environment env) {
            String issuer = env.getProperty("CAMPUS_JWT_ISSUER_URI", "");
            String jwks = env.getProperty("CAMPUS_JWT_JWK_SET_URI", "");
            String audience = env.getProperty("app.jwt.audience", "haksapick");
            if (issuer.isBlank() || jwks.isBlank() || audience.isBlank())
                throw new IllegalStateException("Production requires CAMPUS_JWT_ISSUER_URI, CAMPUS_JWT_JWK_SET_URI and a nonempty audience");
            return validate(NimbusJwtDecoder.withJwkSetUri(jwks).build(), issuer, audience);
        }
        // No adapter fallback: absence of the platform ApiResponseAdapter prevents startup.
    }
}
