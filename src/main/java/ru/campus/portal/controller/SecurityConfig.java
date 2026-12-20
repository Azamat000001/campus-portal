package ru.campus.portal.controller;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import ru.campus.portal.service.AccountService;

@Configuration
@EnableScheduling
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean SecurityContextRepository securityContextRepository() { return new HttpSessionSecurityContextRepository(); }
    @Bean DaoAuthenticationProvider authenticationProvider(AccountService accounts, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(accounts);
        provider.setPasswordEncoder(encoder);
        return provider;
    }
    @Bean AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception { return config.getAuthenticationManager(); }

    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, DaoAuthenticationProvider provider,
                                                   SecurityContextRepository contexts, AccountService accounts, org.springframework.core.env.Environment environment) throws Exception {
        boolean demo = environment.matchesProfiles("demo & !prod & !production & !staging");
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        if (environment.matchesProfiles("prod | production | staging")) {
            csrfRepository.setCookieCustomizer(cookie -> cookie.secure(true));
        }
        if (!demo) {
            http.authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.POST, "/api/assignments", "/api/assignments/*/submit").denyAll()
                .requestMatchers(HttpMethod.GET, "/api/assignments/*/material", "/api/assignments/submissions/*/file").denyAll());
        }
        http.headers(h -> h.contentSecurityPolicy(p -> p.policyDirectives(
                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'")))
            .authenticationProvider(provider)
            .addFilterBefore(new AccountStatusFilter(accounts),
                    org.springframework.security.web.access.intercept.AuthorizationFilter.class)
            .securityContext(c -> c.securityContextRepository(contexts))
            .csrf(c -> c.csrfTokenRepository(csrfRepository)
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .formLogin(c -> c.disable())
            .httpBasic(c -> c.disable())
            .authorizeHttpRequests(a -> a
                .requestMatchers("/", "/index.html", "/about", "/about.html", "/about.css", "/about-nav.js", "/translations.js", "/i18n.js", "/i18n-init.js", "/i18n.css", "/visual.css", "/about-campus.webp", "/about-learning.webp", "/styles.css", "/portal.css", "/theme.js", "/components.js", "/offerings.js", "/payments.js", "/tasks.js", "/structure.js", "/app.js", "/assistant.js", "/favicon.ico", "/api/auth/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/courses").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/students", "/api/teachers").hasRole("ADMIN")
                .requestMatchers("/api/teacher/**").hasRole("TEACHER")
                .requestMatchers(HttpMethod.GET, "/api/grades").hasAnyRole("TEACHER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/grades").hasAnyRole("TEACHER", "ADMIN")
                .anyRequest().authenticated());
        return http.build();
    }
}
