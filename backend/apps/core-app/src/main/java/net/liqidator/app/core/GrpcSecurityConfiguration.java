package net.liqidator.app.core;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.grpc.server.security.AuthenticationProcessInterceptor;
import org.springframework.grpc.server.security.GrpcSecurity;
import org.springframework.security.config.Customizer;

/**
 * ARCHITECTURE-012: the core validates the user's access token itself on every gRPC call. The decoder comes from
 * spring.security.oauth2.resourceserver.jwt.* (issuer, audience, expiry, signature); nothing here knows Keycloak.
 */
@Configuration(proxyBeanMethods = false)
class GrpcSecurityConfiguration {
    @Bean
    @GlobalServerInterceptor
    AuthenticationProcessInterceptor jwtAuthentication(GrpcSecurity grpc) throws Exception {
        // shortcut: any authenticated user may manage users (BUSINESS/AUTHORIZATION-002), replace with an Authorization BC check
        return grpc.authorizeRequests(requests -> requests.allRequests().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }
}
