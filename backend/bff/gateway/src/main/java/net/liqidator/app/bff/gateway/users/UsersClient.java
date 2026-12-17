package net.liqidator.app.bff.gateway.users;

import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import net.liqidator.app.bff.gateway.CoreCallProperties;
import net.liqidator.app.contracts.users.v1.CreateUserRequest;
import net.liqidator.app.contracts.users.v1.DeleteUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserResponse;
import net.liqidator.app.contracts.users.v1.ListUsersRequest;
import net.liqidator.app.contracts.users.v1.UsersServiceGrpc.UsersServiceBlockingStub;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.grpc.client.ImportGrpcClients;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The BFF's side of the Users contract: every call carries the session's access token and
 * a deadline.
 */
@Component
@ImportGrpcClients(target = "core", types = UsersServiceBlockingStub.class)
@EnableConfigurationProperties(CoreCallProperties.class)
class UsersClient {

	private static final Metadata.Key<String> AUTHORIZATION = Metadata.Key.of("authorization",
			Metadata.ASCII_STRING_MARSHALLER);

	private final UsersServiceBlockingStub stub;

	private final OAuth2AuthorizedClientManager clients;

	private final Duration deadline;

	UsersClient(UsersServiceBlockingStub stub, OAuth2AuthorizedClientManager clients, CoreCallProperties core) {
		this.stub = stub;
		this.clients = clients;
		this.deadline = core.deadline();
	}

	UUID create(UUID registrationId, String email, String firstName, String lastName) {
		var request = CreateUserRequest.newBuilder()
			.setRegistrationId(registrationId.toString())
			.setEmail(email)
			.setFirstName(firstName)
			.setLastName(lastName)
			.build();
		return UUID.fromString(call(s -> s.createUser(request)).getUserId());
	}

	GetUserResponse get(UUID userId) {
		var request = GetUserRequest.newBuilder().setUserId(userId.toString()).build();
		return call(s -> s.getUser(request));
	}

	List<GetUserResponse> list() {
		return call(s -> s.listUsers(ListUsersRequest.getDefaultInstance())).getUsersList();
	}

	void delete(UUID userId) {
		var request = DeleteUserRequest.newBuilder().setUserId(userId.toString()).build();
		call(s -> s.deleteUser(request));
	}

	private <T> T call(Function<UsersServiceBlockingStub, T> rpc) {
		var headers = new Metadata();
		headers.put(AUTHORIZATION, "Bearer " + accessToken());
		return rpc.apply(stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
			.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers)));
	}

	private String accessToken() {
		var http = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
		var request = OAuth2AuthorizeRequest.withClientRegistrationId("keycloak")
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
