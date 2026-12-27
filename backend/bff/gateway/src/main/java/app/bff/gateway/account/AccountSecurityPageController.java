package app.bff.gateway.account;

import app.bff.gateway.IdentityProviderProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The page "account-security" of contracts/external/identity-v1.yaml. The identity
 * provider owns passwords and passkeys (BUSINESS/IDENTITY-005), so this only says where
 * its page is.
 */
@RestController
@EnableConfigurationProperties(IdentityProviderProperties.class)
@RequestMapping("/api/identity/v1/pages/account-security")
class AccountSecurityPageController {

	private final String url;

	AccountSecurityPageController(ClientRegistrationRepository registrations, IdentityProviderProperties provider) {
		this.url = registrations.findByRegistrationId(IdentityProviderProperties.REGISTRATION_ID)
			.getProviderDetails()
			.getIssuerUri() + provider.accountSecurityPath();
	}

	record AccountSecurityPageResponse(String url) {
	}

	@GetMapping
	AccountSecurityPageResponse page() {
		return new AccountSecurityPageResponse(url);
	}

}
