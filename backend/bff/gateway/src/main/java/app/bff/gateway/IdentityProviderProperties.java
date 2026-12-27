package app.bff.gateway;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * What the BFF knows about the identity provider beyond OpenID Connect (TECHNOLOGY-007),
 * prefix {@code app.bff.identity-provider}. Bound and validated once at startup; a change
 * needs a restart.
 *
 * @param accountSecurityPath Path of the page where a person manages their password and
 * passkeys, appended to the issuer. Required, starts with a slash. Depends on the product
 * used as identity provider, not on the environment. Not sensitive. A wrong value opens a
 * page that does not exist.
 */
@Validated
@ConfigurationProperties("app.bff.identity-provider")
public record IdentityProviderProperties(@NotBlank @Pattern(regexp = "/.*") String accountSecurityPath) {

	/**
	 * Spring Security's name for the login. Also part of application.yml, of the login
	 * and callback URLs, and so of the client's setup at the provider.
	 */
	public static final String REGISTRATION_ID = "oidc";

}
