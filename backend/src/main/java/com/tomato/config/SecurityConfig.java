package com.tomato.config;

import com.tomato.auth.config.AdminBootstrapProperties;
import com.tomato.auth.config.CookieProperties;
import com.tomato.auth.config.JwtProperties;
import com.tomato.dispatch.config.DispatchProperties;
import com.tomato.support.config.SupportProperties;
import com.tomato.tracking.config.TrackingProperties;
import com.tomato.auth.security.CsrfOriginValidationFilter;
import com.tomato.auth.security.JwtAuthenticationFilter;
import com.tomato.auth.security.RestAccessDeniedHandler;
import com.tomato.auth.security.RestAuthenticationEntryPoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties({JwtProperties.class, CookieProperties.class, AdminBootstrapProperties.class, DispatchProperties.class, TrackingProperties.class, SupportProperties.class})
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/health",
            "/api/health/**",
            "/api/auth/health",
            "/api/auth/register/customer",
            "/api/auth/register/restaurant",
            "/api/auth/register/rider",
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/api/auth/forgot-password",
            "/api/auth/reset-password",
            "/actuator/health",
            "/actuator/info",
            "/docs",
            "/docs/**",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**"
    };

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CsrfOriginValidationFilter csrfOriginValidationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final boolean evalHooksEnabled;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            CsrfOriginValidationFilter csrfOriginValidationFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            @Value("${app.eval.enabled:false}") boolean evalHooksEnabled
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.csrfOriginValidationFilter = csrfOriginValidationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.evalHooksEnabled = evalHooksEnabled;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                // Stateless JWT API; cookie-backed refresh/logout endpoints are protected by SameSite + CsrfOriginValidationFilter.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/eval/actors").access((authentication, ctx) ->
                                new org.springframework.security.authorization.AuthorizationDecision(evalHooksEnabled))
                        .requestMatchers(HttpMethod.GET, "/api/uploads/**").permitAll()
                        .requestMatchers("/api/auth/me").authenticated()
                        // Owner routes MUST precede public /api/restaurants/{id} matchers.
                        .requestMatchers("/api/restaurants/me", "/api/restaurants/me/**").hasRole("RESTAURANT")
                        .requestMatchers(HttpMethod.POST, "/api/restaurants").hasRole("RESTAURANT")
                        .requestMatchers(HttpMethod.GET, "/api/restaurants", "/api/restaurants/*", "/api/restaurants/*/menu", "/api/restaurants/*/categories", "/api/restaurants/*/hours").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/status").hasAnyRole("CUSTOMER", "RESTAURANT", "RIDER")
                        .requestMatchers(HttpMethod.GET, "/api/orders/*/track", "/api/orders/*/eta", "/api/orders/*/tracking/snapshot").hasAnyRole("CUSTOMER", "RIDER", "ADMIN")
                        .requestMatchers("/api/customer/**", "/api/customers/me/**", "/api/cart", "/api/cart/**", "/api/orders", "/api/orders/**", "/api/payments/orders/**", "/api/support/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/restaurant/**").hasRole("RESTAURANT")
                        .requestMatchers("/api/riders/me", "/api/riders/me/**").hasRole("RIDER")
                        .requestMatchers(HttpMethod.POST, "/api/riders/*/location").hasRole("RIDER")
                        .requestMatchers("/api/riders/*/offers", "/api/riders/*/offers/**").hasRole("RIDER")
                        .requestMatchers(HttpMethod.GET, "/api/riders/*").authenticated()
                        .requestMatchers("/api/rider/**").hasRole("RIDER")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(csrfOriginValidationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
