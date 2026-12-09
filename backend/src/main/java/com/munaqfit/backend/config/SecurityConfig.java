package com.munaqfit.backend.config;

import com.munaqfit.backend.security.JwtAuthenticationFilter;
import com.munaqfit.backend.security.RestAuthenticationEntryPoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final UserDetailsService userDetailsService;
    private final RestAuthenticationEntryPoint rest401;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          UserDetailsService userDetailsService,
                          RestAuthenticationEntryPoint rest401) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.userDetailsService = userDetailsService;
        this.rest401 = rest401;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login").permitAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        // Solo el enlace aleatorio de pago; no expone caja ni datos de usuarios.
                        .requestMatchers("/api/public/pagos/**").permitAll()
                        .requestMatchers("/api/public/tienda/**", "/api/mercadopago/webhook").permitAll()
                        .requestMatchers("/api/cliente/**").hasRole("CLIENTE")
                        .requestMatchers("/api/admin/**", "/api/productos/**").hasRole("ADMIN")
                        .requestMatchers("/api/empleado/**", "/api/mercadopago/**").hasAnyRole("ADMIN","EMPLEADO")
                        // Sonda de disponibilidad que usa el cron para que Render
                        // no duerma la instancia. Sin token a proposito.
                        .requestMatchers("/api/health").permitAll()
                        // Health/info de Actuator son publicos para Render y
                        // para el dashboard. metrics/prometheus exigen sesion.
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        // Stream SSE de alertas de stock: EventSource no puede
                        // mandar el header Authorization, asi que el JWT viaja
                        // en ?token= y el controller lo valida a mano. Se abre
                        // aqui solo la ruta; el resto sigue exigiendo sesion.
                        .requestMatchers("/api/alertas/stock").permitAll()
                        // Documentacion de la API: sin esto .anyRequest() la bloquearia
                        .requestMatchers("/v3/api-docs/**").permitAll()
                        .requestMatchers("/swagger-ui/**").permitAll()
                        .requestMatchers("/swagger-ui.html").permitAll()
                        .anyRequest().hasAnyRole("ADMIN","EMPLEADO")
                )
                // Sin token o con token vencido la peticion no esta
                // autenticada: eso es 401, no 403. Sin esto Spring responde
                // 403 y el frontend no puede distinguir "tu sesion expiro"
                // de "no tienes permiso".
                .exceptionHandling(ex -> ex.authenticationEntryPoint(rest401)
                        .accessDeniedHandler((request, response, denied) -> {
                            // sendError(403) redistribuye a /error y puede terminar
                            // convertido en 401 bajo la cadena stateless de seguridad.
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.setCharacterEncoding("UTF-8");
                            response.getWriter().write("{\"status\":403,\"message\":\"Acceso denegado\"}");
                        }))
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
