package net.liqidator.app.core.identity.infrastructure.grpc;

import java.util.function.Function;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import net.liqidator.app.contracts.identity.v1.CompleteLoginRequest;
import net.liqidator.app.contracts.identity.v1.CompleteLoginResponse;
import net.liqidator.app.contracts.identity.v1.GetRegistrationRequest;
import net.liqidator.app.contracts.identity.v1.GetRegistrationResponse;
import net.liqidator.app.contracts.identity.v1.IdentityServiceGrpc;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import net.liqidator.app.core.identity.api.ExternalLogin;
import net.liqidator.app.core.identity.api.IdentityFacade;
import net.liqidator.app.shared.idempotency.RequestInProgressException;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * The gRPC contract of the Identity BC (TECHNOLOGY-008). It only translates; the login
 * comes from the validated access token (OpenID Connect standard claims), never from the
 * request.
 */
@Component
class IdentityGrpcService extends IdentityServiceGrpc.IdentityServiceImplBase {

	private final IdentityFacade identity;

	IdentityGrpcService(IdentityFacade identity) {
		this.identity = identity;
	}

	@Override
	public void getRegistration(GetRegistrationRequest request, StreamObserver<GetRegistrationResponse> out) {
		reply(out, login -> GetRegistrationResponse.newBuilder().setState(state(identity.registration(login))).build());
	}

	@Override
	public void completeLogin(CompleteLoginRequest request, StreamObserver<CompleteLoginResponse> out) {
		reply(out, login -> CompleteLoginResponse.newBuilder().setState(state(identity.completeLogin(login))).build());
	}

	private static RegistrationState state(net.liqidator.app.core.identity.api.RegistrationState state) {
		return switch (state) {
			case NOT_STARTED -> RegistrationState.REGISTRATION_STATE_NOT_STARTED;
			case EMAIL_REQUIRED -> RegistrationState.REGISTRATION_STATE_EMAIL_REQUIRED;
			case COMPLETING -> RegistrationState.REGISTRATION_STATE_COMPLETING;
			case REGISTERED -> RegistrationState.REGISTRATION_STATE_REGISTERED;
			case USER_DELETED -> RegistrationState.REGISTRATION_STATE_USER_DELETED;
		};
	}

	private static <T> void reply(StreamObserver<T> out, Function<ExternalLogin, T> call) {
		T response;
		try {
			response = call.apply(login());
		}
		catch (StatusRuntimeException e) {
			out.onError(e);
			return;
		}
		catch (RequestInProgressException e) {
			out.onError(Status.ABORTED.withDescription("the registration is still running").asRuntimeException());
			return;
		}
		out.onNext(response);
		out.onCompleted();
	}

	private static ExternalLogin login() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof Jwt token
				&& hasText(token.getClaimAsString("iss")) && hasText(token.getSubject())) {
			return new ExternalLogin(token.getClaimAsString("iss"), token.getSubject(), token.getClaimAsString("email"),
					Boolean.TRUE.equals(token.getClaimAsBoolean("email_verified")),
					token.getClaimAsString("given_name"), token.getClaimAsString("family_name"));
		}
		throw Status.UNAUTHENTICATED.withDescription("the access token names no user").asRuntimeException();
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

}
