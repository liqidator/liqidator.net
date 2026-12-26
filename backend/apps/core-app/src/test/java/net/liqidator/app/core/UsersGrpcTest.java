package net.liqidator.app.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import io.grpc.BindableService;
import io.grpc.CallOptions;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.stub.AbstractStub;
import io.grpc.stub.ClientCalls;
import io.grpc.stub.MetadataUtils;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import net.liqidator.app.contracts.identity.v1.CompleteLoginRequest;
import net.liqidator.app.contracts.identity.v1.GetRegistrationRequest;
import net.liqidator.app.contracts.identity.v1.IdentityServiceGrpc;
import net.liqidator.app.contracts.identity.v1.RegistrationRefusal;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import net.liqidator.app.contracts.identity.v1.SubmitCodeRequest;
import net.liqidator.app.contracts.identity.v1.SubmitCodeResponse;
import net.liqidator.app.contracts.identity.v1.SubmitEmailRequest;
import net.liqidator.app.contracts.identity.v1.SubmitEmailResponse;
import net.liqidator.app.contracts.users.v1.CreateUserRequest;
import net.liqidator.app.contracts.users.v1.DeleteUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserResponse;
import net.liqidator.app.contracts.users.v1.ListUsersRequest;
import net.liqidator.app.contracts.users.v1.UsersServiceGrpc;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The core's gRPC API through the production security configuration; only the key set
 * behind it is a test's.
 */
// In-process server names are global to the JVM and test contexts stay cached, so only
// this context gets one.
@SpringBootTest(properties = "spring.grpc.server.inprocess.name=core-test")
class UsersGrpcTest extends UsersDatabaseTest {

	static final String ISSUER = "https://issuer.test/realms/liqidator"; // as in
																			// src/test/resources/application.properties
	static final String AUDIENCE = "liqidator-core";
	static final RSAKey KEY = newKey("trusted");
	static final RSAKey UNTRUSTED_KEY = newKey("untrusted"); // signs well, but is not in
																// the served key set
	static final HttpServer JWKS = serveKeySet();

	@DynamicPropertySource
	static void jwks(DynamicPropertyRegistry registry) {
		registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
				() -> "http://localhost:" + JWKS.getAddress().getPort() + "/jwks");
	}

	@AfterAll
	static void stopKeySet() {
		JWKS.stop(0);
	}

	@Value("${spring.grpc.server.inprocess.name}")
	String serverName;

	@Autowired
	List<BindableService> services;

	@Test
	void createGetDeleteRoundTrip() throws Exception {
		var users = asUser();
		var key = UUID.randomUUID().toString();

		var created = users.createUser(create(key, " ada@example.com ", "Ada", "")).getUserId();

		var found = users.getUser(GetUserRequest.newBuilder().setUserId(created).build());
		assertThat(found.getEmail()).isEqualTo("ada@example.com");
		assertThat(found.getFirstName()).isEqualTo("Ada");
		assertThat(found.getLastName()).isEmpty();
		assertThat(users.createUser(create(key, "ada@example.com", "Ada", "")).getUserId())
			.as("a retry returns the first user")
			.isEqualTo(created);

		users.deleteUser(DeleteUserRequest.newBuilder().setUserId(created).build());
		assertThat(code(() -> users.getUser(GetUserRequest.newBuilder().setUserId(created).build())))
			.isEqualTo(Status.Code.NOT_FOUND);
	}

	@Test
	void listHasTheUsersThatAreNotDeleted() throws Exception {
		var users = asUser();
		var kept = users.createUser(create(UUID.randomUUID().toString(), "b-list@example.com", "Bo", "")).getUserId();
		var first = users.createUser(create(UUID.randomUUID().toString(), "a-list@example.com", "", "")).getUserId();
		var gone = users.createUser(create(UUID.randomUUID().toString(), "c-list@example.com", "", "")).getUserId();
		users.deleteUser(DeleteUserRequest.newBuilder().setUserId(gone).build());

		var ids = users.listUsers(ListUsersRequest.getDefaultInstance())
			.getUsersList()
			.stream()
			.map(GetUserResponse::getUserId)
			.toList();

		assertThat(ids).containsSubsequence(first, kept).doesNotContain(gone);
	}

	@Test
	void deletingTwiceIsOkAndAnUnknownUserIsNotFound() throws Exception {
		var users = asUser();
		var id = users.createUser(create(UUID.randomUUID().toString(), "twice@example.com", "", "")).getUserId();

		users.deleteUser(DeleteUserRequest.newBuilder().setUserId(id).build());
		users.deleteUser(DeleteUserRequest.newBuilder().setUserId(id).build());

		assertThat(code(
				() -> users.deleteUser(DeleteUserRequest.newBuilder().setUserId(UUID.randomUUID().toString()).build())))
			.isEqualTo(Status.Code.NOT_FOUND);
	}

	@Test
	void recreatingARegistrationOfADeletedUserIsAFailedPrecondition() throws Exception {
		var users = asUser();
		var key = UUID.randomUUID().toString();
		var id = users.createUser(create(key, "gone@example.com", "", "")).getUserId();
		users.deleteUser(DeleteUserRequest.newBuilder().setUserId(id).build());

		assertThat(code(() -> users.createUser(create(key, "gone@example.com", "", ""))))
			.isEqualTo(Status.Code.FAILED_PRECONDITION);
	}

	@Test
	void theSameKeyWithOtherDataAlreadyExists() throws Exception {
		var users = asUser();
		var key = UUID.randomUUID().toString();
		users.createUser(create(key, "one-grpc@example.com", "", ""));

		assertThatThrownBy(() -> users.createUser(create(key, "two-grpc@example.com", "", "")))
			.isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
				assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.ALREADY_EXISTS);
				assertThat(String.valueOf(e.getStatus().getDescription())).doesNotContain("example.com");
			});
	}

	@Test
	void aRequestThatIsStillRunningIsAborted() throws Exception {
		var key = UUID.randomUUID();
		var transactions = new TransactionTemplate(
				new JdbcTransactionManager(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), "users", "users-test")));
		var running = JdbcClient
			.create(((JdbcTransactionManager) transactions.getTransactionManager()).getDataSource());

		transactions.executeWithoutResult(status -> {
			running.sql("INSERT INTO users.idempotency_key VALUES (?, 'users.register', ?, 'x', NULL, now())")
				.params(ISSUER + "|tester", key)
				.update();
			assertThat(code(() -> {
				try {
					asUser().createUser(create(key.toString(), "running@example.com", "", ""));
				}
				catch (JOSEException e) {
					throw new IllegalStateException(e);
				}
			})).isEqualTo(Status.Code.ABORTED);
			status.setRollbackOnly();
		});
	}

	@Test
	void anotherSubjectWithTheSameKeyGetsAnotherUser() throws Exception {
		var request = create(UUID.randomUUID().toString(), "subject@example.com", "", "");

		assertThat(asUser("other").createUser(request).getUserId())
			.isNotEqualTo(asUser("tester").createUser(request).getUserId());
	}

	@Test
	@SuppressWarnings("deprecation")
	void aMissingKeyIsInvalid() throws Exception {
		var users = asUser();
		var request = CreateUserRequest.newBuilder()
			.setRegistrationId(UUID.randomUUID().toString())
			.setEmail("no-key@example.com")
			.build();

		assertThat(code(() -> users.createUser(request))).isEqualTo(Status.Code.INVALID_ARGUMENT);
	}

	@Test
	void aTokenWithoutSubjectCannotCreateAUser() throws Exception {
		var users = asUser(null);

		assertThat(code(() -> users.createUser(create(UUID.randomUUID().toString(), "no-subject@example.com", "", ""))))
			.isEqualTo(Status.Code.UNAUTHENTICATED);
		assertThat(admin().sql("SELECT count(*) FROM users.app_user WHERE email = 'no-subject@example.com'")
			.query(Long.class)
			.single()).isZero();
	}

	@Test
	void invalidInputIsAnInvalidArgumentThatDoesNotEchoTheInput() throws Exception {
		var users = asUser();

		assertThatThrownBy(
				() -> users.createUser(create(UUID.randomUUID().toString(), "secret-not-an-address", "", "")))
			.isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
				assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
				assertThat(String.valueOf(e.getStatus().getDescription())).doesNotContain("secret");
			});
		assertThat(code(() -> users.createUser(create("not-a-uuid", "a@example.com", "", ""))))
			.isEqualTo(Status.Code.INVALID_ARGUMENT);
		assertThat(code(() -> users.getUser(GetUserRequest.newBuilder().setUserId("x").build())))
			.isEqualTo(Status.Code.INVALID_ARGUMENT);
		assertThat(code(() -> users.deleteUser(DeleteUserRequest.newBuilder().setUserId("x").build())))
			.isEqualTo(Status.Code.INVALID_ARGUMENT);
	}

	@Test
	void aMissingOrInvalidTokenIsUnauthenticated() throws Exception {
		var soon = Instant.now().plusSeconds(300);
		var tokens = new String[] { null, "not-a-jwt", token(KEY, ISSUER, AUDIENCE, Instant.now().minusSeconds(300)),
				token(KEY, "https://evil.test/realms/liqidator", AUDIENCE, soon),
				token(KEY, ISSUER, "another-api", soon), token(UNTRUSTED_KEY, ISSUER, AUDIENCE, soon) };
		for (var token : tokens) {
			var users = stub(token);
			assertThat(code(
					() -> users.getUser(GetUserRequest.newBuilder().setUserId(UUID.randomUUID().toString()).build())))
				.as("token %s", token == null ? "missing" : token.substring(0, Math.min(12, token.length())))
				.isEqualTo(Status.Code.UNAUTHENTICATED);
		}
	}

	@Test
	void theLoginComesFromTheToken() throws Exception {
		var subject = UUID.randomUUID().toString();
		var claims = new JWTClaimsSet.Builder().subject(subject)
			.claim("email", subject + "@example.com")
			.claim("email_verified", true)
			.claim("given_name", "Ada")
			.claim("family_name", "Lovelace")
			.claim("birthdate", "1990-02-28");
		var identity = identity(token(KEY, ISSUER, AUDIENCE, Instant.now().plusSeconds(300), claims));

		assertThat(identity.getRegistration(GetRegistrationRequest.getDefaultInstance()).getState())
			.isEqualTo(RegistrationState.REGISTRATION_STATE_NOT_STARTED);
		assertThat(identity.completeLogin(CompleteLoginRequest.getDefaultInstance()).getState())
			.isEqualTo(RegistrationState.REGISTRATION_STATE_REGISTERED);
		assertThat(admin()
			.sql("SELECT concat_ws(' ', first_name, last_name, date_of_birth) FROM users.app_user WHERE email = ?")
			.param(subject + "@example.com")
			.query(String.class)
			.single()).isEqualTo("Ada Lovelace 1990-02-28");
	}

	@Test
	void anIncompleteOrInvalidBirthdateIsLeftOut() throws Exception {
		for (var birthdate : new Object[] { "", "1990", "0000-02-28", "1990-02-30", 1990 }) {
			var subject = UUID.randomUUID().toString();
			var claims = new JWTClaimsSet.Builder().subject(subject)
				.claim("email", subject + "@example.com")
				.claim("email_verified", true)
				.claim("birthdate", birthdate);

			assertThat(identity(token(KEY, ISSUER, AUDIENCE, Instant.now().plusSeconds(300), claims))
				.completeLogin(CompleteLoginRequest.getDefaultInstance())
				.getState()).as("birthdate %s", birthdate).isEqualTo(RegistrationState.REGISTRATION_STATE_REGISTERED);
			assertThat(admin().sql("SELECT count(*) FROM users.app_user WHERE email = ? AND date_of_birth IS NULL")
				.param(subject + "@example.com")
				.query(Long.class)
				.single()).isOne();
		}
	}

	@Test
	void aTokenWithoutVerifiedEmailOrSubjectCreatesNoUser() throws Exception {
		var soon = Instant.now().plusSeconds(300);
		var unverified = new JWTClaimsSet.Builder().subject(UUID.randomUUID().toString()).claim("email", "un@verified");
		assertThat(identity(token(KEY, ISSUER, AUDIENCE, soon, unverified))
			.completeLogin(CompleteLoginRequest.getDefaultInstance())
			.getState()).isEqualTo(RegistrationState.REGISTRATION_STATE_EMAIL_REQUIRED);

		var nobody = new JWTClaimsSet.Builder().claim("email", "no@body").claim("email_verified", true);
		assertThat(code(() -> {
			try {
				identity(token(KEY, ISSUER, AUDIENCE, soon, nobody))
					.completeLogin(CompleteLoginRequest.getDefaultInstance());
			}
			catch (JOSEException e) {
				throw new IllegalStateException(e);
			}
		})).isEqualTo(Status.Code.UNAUTHENTICATED);
	}

	@Test
	void aRefusedCodeIsAnAnswerAndInvalidInputAnError() throws Exception {
		var subject = UUID.randomUUID().toString();
		var claims = new JWTClaimsSet.Builder().subject(subject).claim("email", subject + "@unverified.test");
		var identity = identity(token(KEY, ISSUER, AUDIENCE, Instant.now().plusSeconds(300), claims));

		assertThat(identity.getRegistration(GetRegistrationRequest.getDefaultInstance()).getEmail())
			.isEqualTo(subject + "@unverified.test");
		assertThatThrownBy(() -> identity.submitEmail(SubmitEmailRequest.newBuilder().setEmail("secret").build()))
			.isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
				assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
				assertThat(e.getStatus().getDescription()).doesNotContain("secret");
			});
		assertThat(identity.submitEmail(SubmitEmailRequest.newBuilder().setEmail(subject + "@example.com").build()))
			.isEqualTo(
					SubmitEmailResponse.newBuilder().setState(RegistrationState.REGISTRATION_STATE_CODE_SENT).build());
		assertThat(identity.submitEmail(SubmitEmailRequest.newBuilder().setEmail("other@example.com").build())
			.getRefusal()).isEqualTo(RegistrationRefusal.REGISTRATION_REFUSAL_RESEND_TOO_SOON);
		assertThat(identity.getRegistration(GetRegistrationRequest.getDefaultInstance()).getEmail())
			.isEqualTo(subject + "@example.com");

		assertThat(code(() -> identity.submitCode(SubmitCodeRequest.newBuilder().setCode("1").build())))
			.isEqualTo(Status.Code.INVALID_ARGUMENT);
		admin().sql("UPDATE identity.pending_registration SET code_hash = 'x' WHERE subject = ?")
			.param(subject)
			.update();
		assertThat(identity.submitCode(SubmitCodeRequest.newBuilder().setCode("123456").build()))
			.isEqualTo(SubmitCodeResponse.newBuilder()
				.setState(RegistrationState.REGISTRATION_STATE_CODE_SENT)
				.setRefusal(RegistrationRefusal.REGISTRATION_REFUSAL_CODE_WRONG)
				.build());
	}

	@Test
	void onlyOurServicesAreRegisteredAndEveryMethodNeedsAToken() {
		var names = services.stream().map(s -> s.bindService().getServiceDescriptor().getName()).toList();
		assertThat(names).as("reflection and health are off")
			.containsExactlyInAnyOrder("liqidator.users.v1.UsersService", "liqidator.identity.v1.IdentityService");

		var channel = channel();
		try {
			services.forEach(service -> service.bindService().getMethods().forEach(method -> {
				var raw = MethodDescriptor.<byte[], byte[]>newBuilder()
					.setType(MethodDescriptor.MethodType.UNARY)
					.setFullMethodName(method.getMethodDescriptor().getFullMethodName())
					.setRequestMarshaller(RAW)
					.setResponseMarshaller(RAW)
					.build();
				assertThat(code(() -> ClientCalls.blockingUnaryCall(channel, raw, CallOptions.DEFAULT, new byte[0])))
					.as(raw.getFullMethodName())
					.isEqualTo(Status.Code.UNAUTHENTICATED);
			}));
		}
		finally {
			channel.shutdownNow();
		}
	}

	// --- helpers

	private UsersServiceGrpc.UsersServiceBlockingStub asUser() throws JOSEException {
		return asUser("tester");
	}

	private UsersServiceGrpc.UsersServiceBlockingStub asUser(String subject) throws JOSEException {
		return stub(token(KEY, ISSUER, AUDIENCE, Instant.now().plusSeconds(300), subject));
	}

	private UsersServiceGrpc.UsersServiceBlockingStub stub(String token) {
		return withToken(UsersServiceGrpc.newBlockingStub(channel()), token);
	}

	private IdentityServiceGrpc.IdentityServiceBlockingStub identity(String token) {
		return withToken(IdentityServiceGrpc.newBlockingStub(channel()), token);
	}

	private static <S extends AbstractStub<S>> S withToken(S stub, String token) {
		if (token == null) {
			return stub;
		}
		var metadata = new Metadata();
		metadata.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer " + token);
		return stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata));
	}

	private ManagedChannel channel() {
		return InProcessChannelBuilder.forName(serverName).build(); // short test JVM:
																	// closed at exit
	}

	private static CreateUserRequest create(String key, String email, String first, String last) {
		return CreateUserRequest.newBuilder()
			.setIdempotencyKey(key)
			.setEmail(email)
			.setFirstName(first)
			.setLastName(last)
			.build();
	}

	private static Status.Code code(Runnable call) {
		try {
			call.run();
		}
		catch (StatusRuntimeException e) {
			return e.getStatus().getCode();
		}
		return Status.Code.OK;
	}

	private static String token(RSAKey key, String issuer, String audience, Instant expires) throws JOSEException {
		return token(key, issuer, audience, expires, "tester");
	}

	private static String token(RSAKey key, String issuer, String audience, Instant expires, String subject)
			throws JOSEException {
		return token(key, issuer, audience, expires, new JWTClaimsSet.Builder().subject(subject));
	}

	private static String token(RSAKey key, String issuer, String audience, Instant expires,
			JWTClaimsSet.Builder builder) throws JOSEException {
		var claims = builder.issuer(issuer)
			.audience(audience)
			.issueTime(Date.from(Instant.now().minusSeconds(600)))
			.expirationTime(Date.from(expires))
			.build();
		var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
		jwt.sign(new RSASSASigner(key));
		return jwt.serialize();
	}

	private static RSAKey newKey(String id) {
		try {
			return new RSAKeyGenerator(2048).keyID(id).generate();
		}
		catch (JOSEException e) {
			throw new IllegalStateException(e);
		}
	}

	private static HttpServer serveKeySet() {
		try {
			var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			var body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
			server.createContext("/jwks", exchange -> {
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
				exchange.close();
			});
			server.start();
			return server;
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static final MethodDescriptor.Marshaller<byte[]> RAW = new MethodDescriptor.Marshaller<>() {
		@Override
		public InputStream stream(byte[] value) {
			return new ByteArrayInputStream(value);
		}

		@Override
		public byte[] parse(InputStream stream) {
			try {
				return stream.readAllBytes();
			}
			catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	};

}
