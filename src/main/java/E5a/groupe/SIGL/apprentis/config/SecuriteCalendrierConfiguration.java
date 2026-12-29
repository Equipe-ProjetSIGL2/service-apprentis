package E5a.groupe.SIGL.apprentis.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class SecuriteCalendrierConfiguration {

    private static final String EXAMENS = "/api/apprentis/*/examens";
    private static final String EXAMEN = "/api/apprentis/*/examens/*";
    private static final String MON_EMPLOI_DU_TEMPS = "/api/apprentis/me/emploi-du-temps";

    @Bean
    SecurityFilterChain securiteCalendrier(HttpSecurity http, ObjectProvider<JwtDecoder> decodageJwt) throws Exception {
        http.securityMatcher(EXAMENS, EXAMEN, MON_EMPLOI_DU_TEMPS)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(erreurs -> erreurs.authenticationEntryPoint(new BearerTokenAuthenticationEntryPoint()))
                .authorizeHttpRequests(acces -> acces
                        .requestMatchers(HttpMethod.POST, EXAMENS).hasRole("RH")
                        .requestMatchers(HttpMethod.PUT, EXAMEN).hasRole("RH")
                        .requestMatchers(HttpMethod.GET, MON_EMPLOI_DU_TEMPS).hasRole("APPRENTI")
                        .anyRequest().denyAll());

        JwtDecoder decodeur = decodageJwt.getIfAvailable();
        if (decodeur != null) {
            JwtAuthenticationConverter conversion = new JwtAuthenticationConverter();
            conversion.setJwtGrantedAuthoritiesConverter(SecuriteCalendrierConfiguration::rolesKeycloak);
            http.oauth2ResourceServer(resource -> resource.jwt(
                    jwt -> jwt.decoder(decodeur).jwtAuthenticationConverter(conversion)));
        }

        // Sans émetteur JWT configuré, les routes de cette chaîne refusent les accès.
        return http.build();
    }

    private static Collection<GrantedAuthority> rolesKeycloak(Jwt jeton) {
        if (jeton.getClaims().get("realm_access") instanceof Map<?, ?> acces
                && acces.get("roles") instanceof Collection<?> roles) {
            return roles.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
        }
        return List.of();
    }
}
