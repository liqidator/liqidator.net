package app.core.identity.infrastructure.grpc;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.function.Function;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import app.contracts.identity.v1.CompleteLoginRequest;
import app.contracts.identity.v1.CompleteLoginResponse;
import app.contracts.identity.v1.GetRegistrationRequest;
import app.contracts.identity.v1.GetRegistrationResponse;
import app.contracts.identity.v1.IdentityServiceGrpc;
import app.contracts.identity.v1.RegistrationRefusal;
import app.contracts.identity.v1.RegistrationState;
import app.contracts.identity.v1.SubmitCodeRequest;
import app.contracts.identity.v1.SubmitCodeResponse;
import app.contracts.identity.v1.SubmitEmailRequest;
import app.contracts.identity.v1.SubmitEmailResponse;
import app.core.identity.api.ExternalLogin;
import app.core.identity.api.IdentityFacade;
import app.core.identity.api.RegistrationBusyException;
import app.core.identity.api.RegistrationRefusedException;
import app.shared.idempotency.RequestInProgressException;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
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
		reply(out, login -> {
			var registration = identity.registration(login);
			return GetRegistrationResponse.newBuilder()
				.setState(state(registration.state()))
				.setEmail(registration.email() == null ? "" : registration.email())
				.build();
		});
	}

	@Override
	public void completeLogin(CompleteLoginRequest request, StreamObserver<CompleteLoginResponse> out) {
		reply(out, login -> CompleteLoginResponse.newBuilder().setState(state(identity.completeLogin(login))).build());
	}

	@Override
	public void submitEmail(SubmitEmailRequest request, StreamObserver<SubmitEmailResponse> out) {
		reply(out, login -> {
			var response = SubmitEmailResponse.newBuilder();
			try {
				return response.setState(state(identity.submitEmail(login, request.getEmail()))).build();
			}
			catch (RegistrationRefusedException e) {
				return response.setState(state(identity.registration(login).state()))
					.setRefusal(refusal(e.reason()))
					.build();
			}
		});
	}

	@Override
	public void submitCode(SubmitCodeRequest request, StreamObserver<SubmitCodeResponse> out) {
		reply(out, login -> {
			var response = SubmitCodeResponse.newBuilder();
			try {
				return response.setState(state(identity.submitCode(login, request.getCode()))).build();
			}
			catch (RegistrationRefusedException e) {
				return response.setState(state(identity.registration(login).state()))
					.setRefusal(refusal(e.reason()))
					.build();
			}
		});
	}

	private static RegistrationRefusal refusal(RegistrationRefusedException.Reason reason) {
		return switch (reason) {
			case CODE_WRONG -> RegistrationRefusal.REGISTRATION_REFUSAL_CODE_WRONG;
			case CODE_EXPIRED -> RegistrationRefusal.REGISTRATION_REFUSAL_CODE_EXPIRED;
			case TOO_MANY_ATTEMPTS -> RegistrationRefusal.REGISTRATION_REFUSAL_TOO_MANY_ATTEMPTS;
			case RESEND_TOO_SOON -> RegistrationRefusal.REGISTRATION_REFUSAL_RESEND_TOO_SOON;
			case TOO_MANY_CODES -> RegistrationRefusal.REGISTRATION_REFUSAL_TOO_MANY_CODES;
		};
	}

	private static RegistrationState state(app.core.identity.api.RegistrationState state) {
		return switch (state) {
			case NOT_STARTED -> RegistrationState.REGISTRATION_STATE_NOT_STARTED;
			case EMAIL_REQUIRED -> RegistrationState.REGISTRATION_STATE_EMAIL_REQUIRED;
			case CODE_SENT -> RegistrationState.REGISTRATION_STATE_CODE_SENT;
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
		catch (IllegalArgumentException e) { // the messages never repeat personal data
			out.onError(Status.INVALID_ARGUMENT.withDescription(e.getMessage()).asRuntimeException());
			return;
		}
		catch (RequestInProgressException | RegistrationBusyException e) {
			out.onError(Status.ABORTED.withDescription("the registration is still running").asRuntimeException());
			return;
		}
		out.onNext(response);
		out.onCompleted();
	}

	private static ExternalLogin login() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof Jwt token
				&& hasText(token.getClaimAsString(JwtClaimNames.ISS)) && hasText(token.getSubject())) {
			return new ExternalLogin(token.getClaimAsString(JwtClaimNames.ISS), token.getSubject(),
					token.getClaimAsString(StandardClaimNames.EMAIL),
					Boolean.TRUE.equals(token.getClaimAsBoolean(StandardClaimNames.EMAIL_VERIFIED)),
					token.getClaimAsString(StandardClaimNames.GIVEN_NAME),
					token.getClaimAsString(StandardClaimNames.FAMILY_NAME),
					date(token.getClaimAsString(StandardClaimNames.BIRTHDATE)));
		}
		throw Status.UNAUTHENTICATED.withDescription("the access token names no user").asRuntimeException();
	}

	/**
	 * Null unless it is a full date. OpenID Connect also allows a year only, and the
	 * claim must never block a login.
	 */
	private static LocalDate date(String value) {
		try {
			return (value != null) ? LocalDate.parse(value) : null;
		}
		catch (DateTimeParseException e) {
			return null;
		}
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

}
