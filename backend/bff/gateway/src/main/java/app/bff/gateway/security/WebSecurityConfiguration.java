package app.bff.gateway.security;

import app.bff.gateway.IdentityProviderProperties;
import app.bff.gateway.page.Problems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.util.StringUtils;

/**
 * The browser's session with the BFF (ARCHITECTURE-012): OIDC login, tokens kept in the
 * server-side session, a 401 instead of a login redirect for {@code /api}, CSRF by cookie
 * and header, logout at the provider too.
 */
@Configuration(proxyBeanMethods = false)
class WebSecurityConfiguration {

	@Bean
	SecurityFilterChain security(HttpSecurity http, ClientRegistrationRepository registrations) throws Exception {
		requireClientSecret(registrations);
		// A null attribute name loads the CSRF token on every request, so the XSRF-TOKEN
		// cookie is always set.
		var csrf = new CsrfTokenRequestAttributeHandler();
		csrf.setCsrfRequestAttributeName(null);

		var logout = new OidcClientInitiatedLogoutSuccessHandler(registrations);
		logout.setPostLogoutRedirectUri("{baseUrl}/");

		http.authorizeHttpRequests(
				a -> a.requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll().anyRequest().authenticated())
			.oauth2Login(Customizer.withDefaults())
			.csrf(c -> c.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
				.csrfTokenRequestHandler(csrf))
			.logout(l -> l.logoutSuccessHandler(logout))
			.exceptionHandling(e -> e
				.defaultAuthenticationEntryPointFor(
						(req, res, ex) -> problem(res, HttpStatus.UNAUTHORIZED, Problems.NO_SESSION),
						PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
				// Without a session the CSRF check fails first; the caller must log in,
				// not fix a header.
				.accessDeniedHandler((req, res, ex) -> {
					var who = SecurityContextHolder.getContext().getAuthentication();
					if (who == null || who instanceof AnonymousAuthenticationToken) {
						problem(res, HttpStatus.UNAUTHORIZED, Problems.NO_SESSION);
					}
					else {
						problem(res, HttpStatus.FORBIDDEN, "Forbidden");
					}
				}));
		return http.build();
	}

	/** Tokens live in the server-side session, so they never reach the browser. */
	@Bean
	OAuth2AuthorizedClientRepository authorizedClientRepository() {
		return new HttpSessionOAuth2AuthorizedClientRepository();
	}

	/** Hands out the access token of the session and refreshes it when it has expired. */
	@Bean
	OAuth2AuthorizedClientManager authorizedClientManager(ClientRegistrationRepository registrations,
			OAuth2AuthorizedClientRepository clients) {
		return new DefaultOAuth2AuthorizedClientManager(registrations, clients);
	}

	/**
	 * TECHNOLOGY-021: fail at startup, not at the first login. Spring keeps an unset
	 * {@code ${APP_BFF_CLIENT_SECRET}} as literal text, so that is rejected too. The
	 * message never contains the value.
	 */
	private static void requireClientSecret(ClientRegistrationRepository registrations) {
		var secret = registrations.findByRegistrationId(IdentityProviderProperties.REGISTRATION_ID).getClientSecret();
		if (!StringUtils.hasText(secret) || secret.startsWith("${")) {
			throw new IllegalStateException("spring.security.oauth2.client.registration."
					+ IdentityProviderProperties.REGISTRATION_ID
					+ ".client-secret is not set: environment variable APP_BFF_CLIENT_SECRET is missing or empty");
		}
	}

	private static void problem(HttpServletResponse response, HttpStatus status, String title) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter().write("{\"title\":\"%s\",\"status\":%d}".formatted(title, status.value()));
	}

}
