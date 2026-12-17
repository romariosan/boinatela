package br.com.appcompregado.config;

import br.com.appcompregado.security.JwtAuthFilter;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({JwtProperties.class, CorsProperties.class, WhatsappProperties.class})
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final CorsProperties corsProperties;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter, CorsProperties corsProperties) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.corsProperties = corsProperties;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/analytics/track").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/verificar-status").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/auth/verificar/solicitar", "/api/auth/verificar/confirmar")
                                .authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/auth/conta").authenticated()
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/robo/fila").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/robo/entrada").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/robo/fila/*/enviada", "/api/robo/fila/*/falhou").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/webhook/whatsapp-scraper",
                                "/api/webhook/radar-ofertas").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/anuncios/meus").authenticated()
                        .requestMatchers("/api/admin/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/anuncios", "/api/anuncios/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categorias", "/api/cidades").permitAll()
                        .requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/anuncios/*/reivindicar").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/anuncios/*/marcar-vendido").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/anuncios").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/anuncios/*/contato").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/anuncios/*").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/anuncios/*").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/anuncios/*/status").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/usuarios/alterar-senha").authenticated()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        java.util.ArrayList<String> patterns = new java.util.ArrayList<>(corsProperties.getAllowedOrigins());
        patterns.addAll(List.of(
                "capacitor://localhost",
                "ionic://localhost",
                "http://localhost",
                "https://localhost",
                "http://localhost:*",
                "https://localhost:*",
                "http://127.0.0.1:*",
                "https://compregado.local",
                "https://appcompregado.com.br",
                "https://www.appcompregado.com.br",
                "https://api.appcompregado.com.br",
                "https://*.romaapp.cloud"));
        config.setAllowedOriginPatterns(patterns);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
