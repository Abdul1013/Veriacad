package org.flexisaf.credentials;

import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** Keeps private campus routes unreachable on the public verifier; v2 public file checks remain available. */
@Configuration
@Profile("public & !private")
class PublicCampusBoundary {
    @Bean
    SecurityFilterChain privateCampusRoutes(HttpSecurity http) throws Exception {
        return http.securityMatcher("/api/v1/auth/**","/api/v1/registrar/**","/api/v1/wallet","/api/v1/wallet/**")
            .authorizeHttpRequests(access->access.anyRequest().denyAll())
            .exceptionHandling(errors->errors.authenticationEntryPoint((req,res,ex)->res.setStatus(404))
                .accessDeniedHandler((req,res,ex)->res.setStatus(404)))
            .build();
    }
}
