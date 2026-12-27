package app.bff.gateway.core;

import io.grpc.Metadata;
import io.grpc.stub.AbstractStub;
import io.grpc.stub.MetadataUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import app.bff.gateway.CoreCallProperties;
import app.bff.gateway.IdentityProviderProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * What every call to the core carries: the access token of the session (ARCHITECTURE-012)
 * and a deadline (TECHNOLOGY-024).
 */
@Component
@EnableConfigurationProperties(CoreCallProperties.class)
public class CoreCalls {

	/** The channel to the core, spring.grpc.client.channel.core. */
	public static final String CHANNEL = "core";

	private static final Metadata.Key<String> AUTHORIZATION = Metadata.Key.of("authorization",
			Metadata.ASCII_STRING_MARSHALLER);

	private final OAuth2AuthorizedClientManager clients;

	private final Duration deadline;

	CoreCalls(OAuth2AuthorizedClientManager clients, CoreCallProperties core) {
		this.clients = clients;
		this.deadline = core.deadline();
	}

	/**
	 * Prepares a stub for one call within the current HTTP request.
	 * @throws SessionExpiredException if the session has no usable token any more
	 */
	public <S extends AbstractStub<S>> S prepare(S stub) {
		var headers = new Metadata();
		headers.put(AUTHORIZATION, "Bearer " + accessToken());
		return stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
			.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
	}

	private String accessToken() {
		var http = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
		var request = OAuth2AuthorizeRequest.withClientRegistrationId(IdentityProviderProperties.REGISTRATION_ID)
			.principal(SecurityContextHolder.getContext().getAuthentication())
			.attribute(HttpServletRequest.class.getName(), http.getRequest())
			.attribute(HttpServletResponse.class.getName(), http.getResponse())
			.build();
		try {
			var client = clients.authorize(request);
			if (client == null) {
				throw new SessionExpiredException(null);
			}
			return client.getAccessToken().getTokenValue();
		}
		catch (OAuth2AuthorizationException e) {
			throw new SessionExpiredException(e);
		}
	}

}
