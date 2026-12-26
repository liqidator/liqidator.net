package net.liqidator.app.core.users.infrastructure.grpc;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import java.util.function.Supplier;
import net.liqidator.app.contracts.users.v1.CreateUserRequest;
import net.liqidator.app.contracts.users.v1.CreateUserResponse;
import net.liqidator.app.contracts.users.v1.DeleteUserRequest;
import net.liqidator.app.contracts.users.v1.DeleteUserResponse;
import net.liqidator.app.contracts.users.v1.GetUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserResponse;
import net.liqidator.app.contracts.users.v1.ListUsersRequest;
import net.liqidator.app.contracts.users.v1.ListUsersResponse;
import net.liqidator.app.contracts.users.v1.UsersServiceGrpc;
import net.liqidator.app.core.users.api.UserNotFoundException;
import net.liqidator.app.core.users.api.UserProfile;
import net.liqidator.app.core.users.api.UsersFacade;
import net.liqidator.app.shared.idempotency.IdempotencyKeyReusedException;
import net.liqidator.app.shared.idempotency.RequestInProgressException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.stereotype.Component;

/**
 * The gRPC contract of the Users BC (TECHNOLOGY-008). It only translates: every rule
 * lives behind the public {@link UsersFacade}. Authentication is the core app's
 * interceptor, in front of every method.
 */
@Component
class UsersGrpcService extends UsersServiceGrpc.UsersServiceImplBase {

	private final UsersFacade users;

	UsersGrpcService(UsersFacade users) {
		this.users = users;
	}

	@Override
	public void createUser(CreateUserRequest request, StreamObserver<CreateUserResponse> out) {
		reply(out, () -> {
			// This contract has no date of birth, and it may be missing (USERS-003).
			var id = users.register(caller(), uuid(request.getIdempotencyKey(), "idempotency_key"), request.getEmail(),
					request.getFirstName(), request.getLastName(), null);
			if (users.find(id).isEmpty()) { // a retried registration whose user was
											// deleted since (USERS-004)
				throw Status.FAILED_PRECONDITION.withDescription("the user of this registration was deleted")
					.asRuntimeException();
			}
			return CreateUserResponse.newBuilder().setUserId(id.toString()).build();
		});
	}

	@Override
	public void getUser(GetUserRequest request, StreamObserver<GetUserResponse> out) {
		reply(out,
				() -> users.find(uuid(request.getUserId(), "user_id"))
					.map(UsersGrpcService::message)
					.orElseThrow(UsersGrpcService::notFound));
	}

	// shortcut: AUTHORIZATION-002, any authenticated user may list; replace with a
	// permission check.
	@Override
	public void listUsers(ListUsersRequest request, StreamObserver<ListUsersResponse> out) {
		reply(out,
				() -> ListUsersResponse.newBuilder()
					.addAllUsers(users.list().stream().map(UsersGrpcService::message).toList())
					.build());
	}

	@Override
	public void deleteUser(DeleteUserRequest request, StreamObserver<DeleteUserResponse> out) {
		reply(out, () -> {
			users.delete(uuid(request.getUserId(), "user_id"));
			return DeleteUserResponse.getDefaultInstance();
		});
	}

	private static GetUserResponse message(UserProfile user) {
		return GetUserResponse.newBuilder()
			.setUserId(user.userId().toString())
			.setEmail(user.email())
			.setFirstName(orEmpty(user.firstName()))
			.setLastName(orEmpty(user.lastName()))
			.build();
	}

	private static <T> void reply(StreamObserver<T> out, Supplier<T> call) {
		T response;
		try {
			response = call.get();
		}
		catch (StatusRuntimeException e) {
			out.onError(e);
			return;
		}
		catch (UserNotFoundException e) {
			out.onError(notFound());
			return;
		}
		catch (IllegalArgumentException e) { // the domain's messages never repeat
												// personal data
			out.onError(Status.INVALID_ARGUMENT.withDescription(e.getMessage()).asRuntimeException());
			return;
		}
		catch (IdempotencyKeyReusedException e) {
			out.onError(Status.ALREADY_EXISTS.withDescription("the idempotency key was used for a different request")
				.asRuntimeException());
			return;
		}
		catch (RequestInProgressException e) {
			out.onError(Status.ABORTED.withDescription("the first request is still running").asRuntimeException());
			return;
		}
		out.onNext(response);
		out.onCompleted();
	}

	/**
	 * Issuer and subject of the validated access token. Without both, different people
	 * would share their idempotency keys, so the call is refused.
	 */
	private static String caller() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof Jwt token) {
			var issuer = token.getClaimAsString(JwtClaimNames.ISS);
			var subject = token.getSubject();
			if (issuer != null && !issuer.isBlank() && subject != null && !subject.isBlank()) {
				return issuer + "|" + subject;
			}
		}
		throw Status.UNAUTHENTICATED.withDescription("the access token names no user").asRuntimeException();
	}

	private static StatusRuntimeException notFound() {
		return Status.NOT_FOUND.withDescription("no such user").asRuntimeException();
	}

	private static UUID uuid(String value, String field) {
		try {
			return UUID.fromString(value);
		}
		catch (IllegalArgumentException e) {
			throw new IllegalArgumentException(field + " is not a UUID");
		}
	}

	private static String orEmpty(String value) {
		return value == null ? "" : value;
	}

}
