package cl.baldovinos.flotas.config;

import cl.baldovinos.flotas.auth.CurrentUser;
import cl.baldovinos.flotas.auth.CurrentUsers;
import cl.baldovinos.flotas.auth.JwtProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

/** Reglas de acceso: qué rutas son públicas, cómo se valida el JWT y qué origen puede llamar a la API. */
@Configuration
@EnableWebSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, CorsConfigurationSource corsSource,
            CurrentUsers currentUsers, ObjectMapper json) throws Exception {
        http
                .csrf(csrf -> csrf.disable()) // no hay cookies de sesión: CSRF no aplica
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
                        // El GPS no tiene JWT: su clave se valida en el servicio.
                        .requestMatchers(HttpMethod.POST, "/api/telemetry", "/api/telemetry/batch").permitAll()
                        .requestMatchers("/ws", "/error", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        // Solo existen en el puerto de administración (management.server.port).
                        .requestMatchers("/actuator/**").permitAll()
                        // Lo único que puede hacer un conductor. Las listas las filtra el servicio.
                        .requestMatchers(HttpMethod.PUT, "/api/auth/password").hasAnyRole("ADMIN", "DRIVER")
                        .requestMatchers(HttpMethod.GET, "/api/auth/me", "/api/vehicles", "/api/alerts").hasAnyRole("ADMIN", "DRIVER")
                        .requestMatchers(HttpMethod.GET, "/api/vehicles/{id}", "/api/vehicles/{id}/positions",
                                "/api/vehicles/{id}/trips")
                        .access((auth, contexto) -> new AuthorizationDecision(
                                auth.get().getPrincipal() instanceof CurrentUser usuario
                                        && usuario.puedeVer(contexto.getVariables().get("id"))))
                        // Cerrado por defecto: una ruta nueva es solo del administrador hasta que se agregue arriba.
                        .anyRequest().hasRole("ADMIN"))
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(jwt -> {
                            var usuario = currentUsers.from(jwt);
                            return UsernamePasswordAuthenticationToken.authenticated(usuario, jwt,
                                    AuthorityUtils.createAuthorityList("ROLE_" + usuario.role()));
                        }))
                        .authenticationEntryPoint((request, response, ex) -> {
                            response.setHeader("WWW-Authenticate", "Bearer");
                            escribirProblema(response, json, HttpStatus.UNAUTHORIZED,
                                    "Falta un token válido: envía Authorization: Bearer <token>");
                        }))
                .exceptionHandling(e -> e.accessDeniedHandler((request, response, ex) ->
                        escribirProblema(response, json, HttpStatus.FORBIDDEN, "No tienes permiso para esto")));
        return http.build();
    }

    private static void escribirProblema(HttpServletResponse response, ObjectMapper json, HttpStatus status,
            String detalle) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        json.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(status, detalle));
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") List<String> origins) {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // La misma clave firma (JwtEncoder) y verifica (JwtDecoder). HS256 exige al menos 256 bits: 32 caracteres ASCII.
    @Bean
    SecretKey jwtSecretKey(JwtProperties jwt) {
        return new SecretKeySpec(jwt.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
        return NimbusJwtDecoder.withSecretKey(jwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();
    }
}
