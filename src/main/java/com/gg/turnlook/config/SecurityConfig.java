package com.gg.turnlook.config;

import com.gg.turnlook.auth.CustomUserDetailsService;
import com.gg.turnlook.auth.handler.JwtAccessDeniedHandler;
import com.gg.turnlook.auth.handler.JwtAuthenticationEntryPoint;
import com.gg.turnlook.auth.jwt.JwtFilter;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;





/**
 * Configuración central de seguridad HTTP y autenticación.
 * Define la cadena de filtros stateless con JWT, las reglas de autorización por ruta,
 * la configuración CORS y los beans de autenticación y codificación de contraseñas.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {


    private final JwtFilter jwtFilter;
    private final JwtAuthenticationEntryPoint authenticationEntryPoint;
    private final JwtAccessDeniedHandler accessDeniedHandler;

    /**
     * Inyecta los componentes necesarios para la autenticación JWT y el manejo de errores de seguridad.
     *
     * @param jwtFilter filtro que valida tokens de acceso en cada solicitud
     * @param authenticationEntryPoint manejador para solicitudes no autenticadas
     * @param accessDeniedHandler manejador para accesos denegados por falta de permisos
     */
    public SecurityConfig(JwtFilter jwtFilter, JwtAuthenticationEntryPoint authenticationEntryPoint, JwtAccessDeniedHandler accessDeniedHandler) {
        this.jwtFilter = jwtFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }


    /**
     * Construye la cadena de filtros de seguridad.
     * La API opera sin estado de sesión, deshabilita CSRF para peticiones autenticadas por token,
     * permite rutas públicas de frontend/autenticación/observabilidad/webhook, expone lecturas GET
     * necesarias para explorar sucursales sin login y exige autenticación para el resto.
     *
     * @param httpSecurity objeto de configuración HTTP de Spring Security
     * @return cadena de filtros configurada
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity) {

        return httpSecurity
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(
                        org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
                .cors(cors ->
                        cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/index.html",
                                "/redireccion.js",
                                "/admin-folder/**",
                                "/configuracion-folder/**",
                                "/creditos-folder/**",
                                "/detalle-mis-turnos-folder/**",
                                "/empleador-folder/**",
                                "/empleado-folder/**",
                                "/error-folder/**",
                                "/formularioempleador-transformarse-folder/**",
                                "/index-folder/**",
                                "/login-folder/**",
                                "/misturnos-folder/**",
                                "/pago-folder/**",
                                "/PerdisteCuenta-folder/**",
                                "/perfil-folder/**",
                                "/recursos/**",
                                "/register-folder/**",
                                "/sucursal-folder/**",
                                "/turnos-folder/**",
                                "/mis-sucursales-folder/**",

                                "/auth/login", "/auth/register", "/auth/refresh",
                                "/auth/forgot-password", "/auth/reset-password", "/auth/reset-password/validate",
                                "/auth/send-verification", "/auth/verify-email", "/auth/verification-status", "/auth/complete-verification",
                                "/usuarios/inicio-sesion",
                                "/usuarios/recuperar-cuenta",
                                "/usuarios/crear",
                                "/observabilidad/404",

                                // El handshake HTTP es público; la autenticación del chat se valida en el frame STOMP CONNECT.
                                "/ws",
                                "/ws/**",

                                "/pagos/webhook",

                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html")
                        .permitAll()
                        // Lecturas públicas necesarias para que un visitante consulte sucursales y disponibilidad antes de iniciar sesión.
                        .requestMatchers(HttpMethod.GET,
                                "/sucursales/listar",
                                "/sucursales/listar/filtrar",
                                "/sucursales/listar/paginado",
                                "/sucursales/recomendaciones",
                                "/sucursales/categorias",
                                "/sucursales/*",
                                "/sucursales/*/elegir-empleado",
                                "/sucursales/*/resenias",
                                "/sucursales/*/resenias/paginado",
                                "/servicios/listar/sucursal/*",
                                "/servicios/*",
                                "/servicios/*/empleados-habilitados",
                                "/turnos/disponibilidad/empleado/*/servicio/*")
                        .permitAll()
                        .anyRequest().authenticated())

                .exceptionHandling(e -> e
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))

                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }


    /**
     * Define la política CORS de la aplicación.
     * La configuración general permite orígenes conocidos de desarrollo y despliegue con credenciales.
     * El endpoint de observabilidad 404 usa una política separada, anónima y sin credenciales,
     * porque recibe reportes desde frontends donde el origen puede variar por entorno.
     *
     * @return fuente de configuración CORS registrada por patrón de ruta
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        config.setAllowedOrigins(List.of(
                "http://127.0.0.1:3000",
                "http://localhost:3000",
                "http://127.0.0.1:4200",
                "http://localhost:4200",
                "http://127.0.0.1:8080",
                "http://localhost:8080",
                "https://appointmee-front-production.up.railway.app",
                "https://appointmee-vcs2.onrender.com"));

        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Retry-After"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);

        CorsConfiguration observabilidad = new CorsConfiguration();
        observabilidad.setAllowedOriginPatterns(List.of("*"));
        observabilidad.setAllowedMethods(List.of("POST", "OPTIONS"));
        observabilidad.setAllowedHeaders(List.of("Content-Type"));
        observabilidad.setAllowCredentials(false);
        source.registerCorsConfiguration("/observabilidad/**", observabilidad);

        return source;
    }


    /**
     * Crea el proveedor de autenticación DAO usado por Spring Security.
     * Resuelve usuarios mediante {@link CustomUserDetailsService} y valida contraseñas con el encoder configurado.
     *
     * @param userDetailsService servicio que carga detalles del usuario por email
     * @param passwordEncoder codificador usado para comparar contraseñas
     * @return proveedor de autenticación configurado
     */
    @Bean
    public DaoAuthenticationProvider authenticationProvider(
            CustomUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {

        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider(userDetailsService);

        authProvider.setPasswordEncoder(passwordEncoder);

        return authProvider;
    }

    /**
     * Expone el {@link AuthenticationManager} construido por Spring a partir de la configuración de autenticación.
     *
     * @param configur configuración de autenticación de Spring Security
     * @return administrador de autenticación de la aplicación
     * @throws Exception si Spring no puede construir el administrador
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configur)
            throws Exception {

        return configur.getAuthenticationManager();
    }

    /**
     * Provee el codificador de contraseñas basado en BCrypt.
     *
     * @return instancia de {@link BCryptPasswordEncoder}
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
