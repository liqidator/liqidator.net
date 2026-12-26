package net.liqidator.app.bff.gateway.account;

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
@RequestMapping("/api/identity/v1/pages/account-security")
class AccountSecurityPageController {

	/** Below the issuer; a page of Keycloak's account console. */
	private static final String KEYCLOAK_PAGE = "/account/account-security/signing-in";

	private final String url;

	AccountSecurityPageController(ClientRegistrationRepository registrations) {
		this.url = registrations.findByRegistrationId("keycloak").getProviderDetails().getIssuerUri() + KEYCLOAK_PAGE;
	}

	record AccountSecurityPageResponse(String url) {
	}

	@GetMapping
	AccountSecurityPageResponse page() {
		return new AccountSecurityPageResponse(url);
	}

}
