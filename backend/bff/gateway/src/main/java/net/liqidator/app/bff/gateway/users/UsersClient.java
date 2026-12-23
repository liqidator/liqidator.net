package net.liqidator.app.bff.gateway.users;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.liqidator.app.bff.gateway.core.CoreCalls;
import net.liqidator.app.contracts.users.v1.CreateUserRequest;
import net.liqidator.app.contracts.users.v1.DeleteUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserRequest;
import net.liqidator.app.contracts.users.v1.GetUserResponse;
import net.liqidator.app.contracts.users.v1.ListUsersRequest;
import net.liqidator.app.contracts.users.v1.UsersServiceGrpc.UsersServiceBlockingStub;
import org.springframework.grpc.client.ImportGrpcClients;
import org.springframework.stereotype.Component;

/**
 * The BFF's side of the Users contract.
 */
@Component
@ImportGrpcClients(target = "core", types = UsersServiceBlockingStub.class)
class UsersClient {

	private final UsersServiceBlockingStub stub;

	private final CoreCalls core;

	UsersClient(UsersServiceBlockingStub stub, CoreCalls core) {
		this.stub = stub;
		this.core = core;
	}

	UUID create(UUID idempotencyKey, String email, String firstName, String lastName) {
		var request = CreateUserRequest.newBuilder()
			.setIdempotencyKey(idempotencyKey.toString())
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
		return rpc.apply(core.prepare(stub));
	}

}
