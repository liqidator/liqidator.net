package net.liqidator.app.bff;

import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.liqidator.app.contracts.identity.v1.CompleteLoginRequest;
import net.liqidator.app.contracts.identity.v1.CompleteLoginResponse;
import net.liqidator.app.contracts.identity.v1.GetRegistrationRequest;
import net.liqidator.app.contracts.identity.v1.GetRegistrationResponse;
import net.liqidator.app.contracts.identity.v1.IdentityServiceGrpc;
import net.liqidator.app.contracts.identity.v1.RegistrationRefusal;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import net.liqidator.app.contracts.identity.v1.SubmitCodeRequest;
import net.liqidator.app.contracts.identity.v1.SubmitCodeResponse;
import net.liqidator.app.contracts.identity.v1.SubmitEmailRequest;
import net.liqidator.app.contracts.identity.v1.SubmitEmailResponse;
import net.liqidator.app.contracts.users.v1.CreateUserRequest;
import net.liqidator.app.contracts.users.v1.CreateUserResponse;
import net.liqidator.app.contracts.users.v1.DeleteUserRequest;
import net.liqidator.app.contracts.users.v1.DeleteUserResponse;
import net.liqidator.app.contracts.users.v1.GetUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserResponse;
import net.liqidator.app.contracts.users.v1.ListUsersRequest;
import net.liqidator.app.contracts.users.v1.ListUsersResponse;
import net.liqidator.app.contracts.users.v1.UsersServiceGrpc;

/**
 * The core as the BFF sees it: its gRPC contracts, with their rules in memory.
 */
final class FakeCore extends UsersServiceGrpc.UsersServiceImplBase {

	private record Stored(String email, String firstName, String lastName, boolean deleted) {
	}

	private static final Metadata.Key<String> AUTHORIZATION = Metadata.Key.of("authorization",
			Metadata.ASCII_STRING_MARSHALLER);

	private final Server server;

	private final Map<UUID, Stored> users = new ConcurrentHashMap<>();

	private record Request(String email, String firstName, String lastName) {
	}

	private record Created(Request request, UUID userId) {
	}

	private final Map<UUID, Created> created = new ConcurrentHashMap<>();

	/** The authorization metadata of each call, in order. */
	final List<String> authorizations = new CopyOnWriteArrayList<>();

	/** The calls that change something, in order. */
	final List<String> writes = new CopyOnWriteArrayList<>();

	/**
	 * When set, every call fails with this status (a core that rejects the BFF's token,
	 * for example).
	 */
	volatile Status failure;

	/** The state of the caller's registration, before and after CompleteLogin. */
	volatile RegistrationState registration;

	volatile RegistrationState afterLogin;

	/** The address the page shows; empty for none. */
	volatile String registrationEmail;

	/** The answer to a submitted email or code, if it is refused. */
	volatile RegistrationRefusal refusal;

	/** Every call takes this long. */
	volatile long delayMillis;

	FakeCore() {
		ServerInterceptor recorder = new ServerInterceptor() {
			@Override
			public <Q, R> ServerCall.Listener<Q> interceptCall(ServerCall<Q, R> call, Metadata headers,
					ServerCallHandler<Q, R> next) {
				authorizations.add(String.valueOf(headers.get(AUTHORIZATION)));
				return next.startCall(call, headers);
			}
		};
		try {
			server = ServerBuilder.forPort(0)
				.addService(ServerInterceptors.intercept(this, recorder))
				.addService(ServerInterceptors.intercept(new Identity(), recorder))
				.build()
				.start();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		Runtime.getRuntime().addShutdownHook(new Thread(server::shutdownNow));
	}

	int port() {
		return server.getPort();
	}

	void reset() {
		authorizations.clear();
		writes.clear();
		failure = null;
		registration = RegistrationState.REGISTRATION_STATE_NOT_STARTED;
		afterLogin = RegistrationState.REGISTRATION_STATE_REGISTERED;
		registrationEmail = "";
		refusal = RegistrationRefusal.REGISTRATION_REFUSAL_UNSPECIFIED;
		delayMillis = 0;
	}

	@Override
	public void createUser(CreateUserRequest request, StreamObserver<CreateUserResponse> out) {
		writes.add("createUser");
		run(out, () -> {
			var key = uuid(request.getIdempotencyKey());
			if (!request.getEmail().contains("@")) {
				throw Status.INVALID_ARGUMENT.withDescription("email is missing or not an address")
					.asRuntimeException();
			}
			var data = new Request(request.getEmail(), request.getFirstName(), request.getLastName());
			var first = created.computeIfAbsent(key, k -> {
				var userId = UUID.randomUUID();
				users.put(userId, new Stored(data.email(), data.firstName(), data.lastName(), false));
				return new Created(data, userId);
			});
			if (!first.request().equals(data)) {
				throw Status.ALREADY_EXISTS.asRuntimeException();
			}
			var id = first.userId();
			if (users.get(id).deleted()) {
				throw Status.FAILED_PRECONDITION.withDescription("the created user was deleted").asRuntimeException();
			}
			return CreateUserResponse.newBuilder().setUserId(id.toString()).build();
		});
	}

	@Override
	public void getUser(GetUserRequest request, StreamObserver<GetUserResponse> out) {
		run(out, () -> {
			var id = uuid(request.getUserId());
			var user = users.get(id);
			if (user == null || user.deleted()) {
				throw Status.NOT_FOUND.withDescription("no such user").asRuntimeException();
			}
			return GetUserResponse.newBuilder()
				.setUserId(id.toString())
				.setEmail(user.email())
				.setFirstName(user.firstName())
				.setLastName(user.lastName())
				.build();
		});
	}

	@Override
	public void listUsers(ListUsersRequest request, StreamObserver<ListUsersResponse> out) {
		run(out, () -> {
			var response = ListUsersResponse.newBuilder();
			users.forEach((id, user) -> {
				if (!user.deleted()) {
					response.addUsers(GetUserResponse.newBuilder()
						.setUserId(id.toString())
						.setEmail(user.email())
						.setFirstName(user.firstName())
						.setLastName(user.lastName()));
				}
			});
			return response.build();
		});
	}

	@Override
	public void deleteUser(DeleteUserRequest request, StreamObserver<DeleteUserResponse> out) {
		writes.add("deleteUser");
		run(out, () -> {
			var id = uuid(request.getUserId());
			if (users.computeIfPresent(id,
					(k, u) -> new Stored(u.email(), u.firstName(), u.lastName(), true)) == null) {
				throw Status.NOT_FOUND.withDescription("no such user").asRuntimeException();
			}
			return DeleteUserResponse.getDefaultInstance();
		});
	}

	private final class Identity extends IdentityServiceGrpc.IdentityServiceImplBase {

		@Override
		public void getRegistration(GetRegistrationRequest request, StreamObserver<GetRegistrationResponse> out) {
			run(out, () -> GetRegistrationResponse.newBuilder()
				.setState(registration)
				.setEmail(registrationEmail)
				.build());
		}

		@Override
		public void completeLogin(CompleteLoginRequest request, StreamObserver<CompleteLoginResponse> out) {
			writes.add("completeLogin");
			run(out, () -> CompleteLoginResponse.newBuilder().setState(afterLogin).build());
		}

		@Override
		public void submitEmail(SubmitEmailRequest request, StreamObserver<SubmitEmailResponse> out) {
			writes.add("submitEmail " + request.getEmail());
			run(out, () -> SubmitEmailResponse.newBuilder().setRefusal(refusal).build());
		}

		@Override
		public void submitCode(SubmitCodeRequest request, StreamObserver<SubmitCodeResponse> out) {
			writes.add("submitCode " + request.getCode());
			run(out, () -> SubmitCodeResponse.newBuilder().setState(afterLogin).setRefusal(refusal).build());
		}

	}

	private <T> void run(StreamObserver<T> out, java.util.function.Supplier<T> call) {
		try {
			Thread.sleep(delayMillis);
			if (failure != null) {
				throw failure.asRuntimeException();
			}
			out.onNext(call.get());
			out.onCompleted();
		}
		catch (io.grpc.StatusRuntimeException e) {
			out.onError(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			out.onError(Status.CANCELLED.asRuntimeException());
		}
	}

	private static UUID uuid(String value) {
		try {
			return UUID.fromString(value);
		}
		catch (IllegalArgumentException e) {
			throw Status.INVALID_ARGUMENT.withDescription("not a UUID").asRuntimeException();
		}
	}

}
