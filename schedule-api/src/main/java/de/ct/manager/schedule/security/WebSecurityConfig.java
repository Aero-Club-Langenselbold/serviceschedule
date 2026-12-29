package de.ct.manager.schedule.security;

import java.util.List;

import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthenticatedAuthorizationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import de.ct.manager.schedule.platform.PlatformAudit;
import de.ct.manager.schedule.settings.CommonSettingsRepository;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.UserDetailsImpl;
import jakarta.servlet.DispatcherType;

@Configuration
@EnableMethodSecurity
// DIRECT keeps the page format the UI reads (totalElements etc. at the top level). VIA_DTO was configured
// before, but never applied: the hand-built ObjectMapper did not register Spring Data's Jackson module.
@EnableSpringDataWebSupport(
    pageSerializationMode = EnableSpringDataWebSupport.PageSerializationMode.DIRECT
)
public class WebSecurityConfig {

    private final UserDetailsService userDetailsService;
    private final CommonSettingsRepository commonSettingsRepository;
    private final Tenants tenants;

    @Value("#{'${cors.allowed-origins}'.split(',')}")
    private List<String> allowedOrigins;

    public WebSecurityConfig(UserDetailsService userDetailsService, CommonSettingsRepository commonSettingsRepository, Tenants tenants) {
        this.userDetailsService = userDetailsService;
        this.commonSettingsRepository = commonSettingsRepository;
        this.tenants = tenants;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS", "HEAD"));
        config.setAllowCredentials(true);
        config.addAllowedHeader("*");
        config.setExposedHeaders(List.of(HttpHeaders.CONTENT_DISPOSITION));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public CorsFilter corsFilter() {
        return new CorsFilter(corsConfigurationSource());
    }

    // Users are either administrators or members (ROLE_USER); what a member may administer is decided by rights.
    // Administrators hold all rights.
    @Bean
    static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("""
            ROLE_ADMIN > PERMISSION_SCHEDULE_MANAGE
            ROLE_ADMIN > PERMISSION_ALARM_MANAGE
            ROLE_ADMIN > PERMISSION_MAINTENANCE_MANAGE
            ROLE_ADMIN > PERMISSION_OPERATIONS_MANAGE
            ROLE_ADMIN > PERMISSION_MEMBER_MANAGE
            ROLE_ADMIN > PERMISSION_EVENT_MANAGE
            ROLE_ADMIN > PERMISSION_FLIGHT_PREPARATION_MANAGE
            """);
    }

    @Bean
    public AuthTokenFilter authenticationJwtTokenFilter(JwtUtils jwtUtils, PlatformAudit audit) {
        return new AuthTokenFilter(jwtUtils, userDetailsService, tenants, audit);
    }

    @Bean
    public AlarmPassphraseFilter alarmPassphraseFilter() {
        return new AlarmPassphraseFilter(commonSettingsRepository, tenants);
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider(userDetailsService);

        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManagerBean(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public RestTemplate restTemplate() {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(5))
                .setResponseTimeout(Timeout.ofSeconds(10))
                .build();
        CloseableHttpClient httpClient = HttpClientBuilder.create()
                .setDefaultRequestConfig(requestConfig)
                .build();
        return new RestTemplate(new HttpComponentsClientHttpRequestFactory(httpClient));
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, AuthEntryPointJwt unauthorizedHandler, AuthTokenFilter authTokenFilter) throws Exception {
        http.cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .exceptionHandling(exception -> exception.authenticationEntryPoint(unauthorizedHandler))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth ->
                // the own clubs of the signed in account: not for kiosk sessions, which keep the club of the tablet
                auth.requestMatchers("/auth/tenants", "/auth/switch-tenant/**").access(regularSession())
                    .requestMatchers("/auth/**", "/public/**").permitAll()
                    .requestMatchers("/swagger-ui/**").permitAll()
                    .requestMatchers("/api-docs/**").permitAll()
                    .requestMatchers("/actuator/**").permitAll()
                    .requestMatchers(CorsUtils::isPreFlightRequest).permitAll()
                    // ASYNC: the end of an answer that was let in before (live channels), by then without its session
                    .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                    // kiosk sessions (shared tablet) reach only maintenance, operations, their own trophies and what their club uses, every other API is
                    // closed to them (granting trophies needs ROLE_ADMIN, which kiosk sessions never have)
                    .requestMatchers("/maintenance/**", "/operations/**", "/achievements/**", "/tenant/current").authenticated()
                    .anyRequest().access(regularSession())
            );

        http.authenticationProvider(authenticationProvider());
        http.addFilterBefore(alarmPassphraseFilter(), UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(authTokenFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private static AuthorizationManager<RequestAuthorizationContext> regularSession() {
        return AuthorizationManagers.allOf(
                AuthenticatedAuthorizationManager.authenticated(),
                AuthorizationManagers.not(AuthorityAuthorizationManager.hasAuthority(UserDetailsImpl.KIOSK)));
    }
}
