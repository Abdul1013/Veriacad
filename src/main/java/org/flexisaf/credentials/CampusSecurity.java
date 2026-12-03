package org.flexisaf.credentials;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/** Installs campus authentication on versioned private routes and enables role guards on controller methods. */
@Configuration
@Profile({"private","migrate"})
@EnableMethodSecurity
class CampusSecurity {
    @Bean
    Argon2PasswordEncoder campusPasswords() {
        return new Argon2PasswordEncoder(16,32,1,19456,2);
    }
    @Bean
    @Profile("private")
    SecurityFilterChain campusRoutes(HttpSecurity http, CampusTokens tokens) throws Exception {
        return http.securityMatcher("/api/v1/wallet", "/api/v1/wallet/**", "/api/v1/registrar/**","/api/v1/auth/**")
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(c -> c.ignoringRequestMatchers("/api/v1/wallet/**","/api/v1/registrar/**","/api/v1/auth/**"))
            .authorizeHttpRequests(a -> a.requestMatchers("/api/v1/auth/**").permitAll()
                .requestMatchers("/api/v1/registrar/**").hasRole("REGISTRAR")
                .anyRequest().hasRole("STUDENT"))
            .addFilterBefore(campusAuthentication(tokens),AuthorizationFilter.class)
            .build();
    }

    private OncePerRequestFilter campusAuthentication(CampusTokens tokens) {
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                String path = request.getRequestURI();
                return !path.startsWith("/api/v1/") || path.startsWith("/api/v1/auth/");
            }
            @Override
            protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
                    throws ServletException,IOException {
                CampusIdentity identity;
                try { identity = tokens.verify(request.getHeader("Authorization")); }
                catch (CredentialFailure failure) {
                    response.setStatus(401);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"campus_authentication_required\"}");
                    return;
                }
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(new UsernamePasswordAuthenticationToken(identity,null,
                    List.of(new SimpleGrantedAuthority("ROLE_"+identity.role()))));
                SecurityContextHolder.setContext(context);
                try { chain.doFilter(request,response); }
                finally { SecurityContextHolder.clearContext(); }
            }
        };
    }
}
