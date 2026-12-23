package net.liqidator.app.bff.gateway.registration;

import net.liqidator.app.bff.gateway.core.CoreCalls;
import net.liqidator.app.contracts.identity.v1.CompleteLoginRequest;
import net.liqidator.app.contracts.identity.v1.GetRegistrationRequest;
import net.liqidator.app.contracts.identity.v1.IdentityServiceGrpc.IdentityServiceBlockingStub;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import org.springframework.grpc.client.ImportGrpcClients;
import org.springframework.stereotype.Component;

/** The BFF's side of the Identity contract. */
@Component
@ImportGrpcClients(target = "core", types = IdentityServiceBlockingStub.class)
class RegistrationClient {

	private final IdentityServiceBlockingStub stub;

	private final CoreCalls core;

	RegistrationClient(IdentityServiceBlockingStub stub, CoreCalls core) {
		this.stub = stub;
		this.core = core;
	}

	RegistrationState state() {
		return core.prepare(stub).getRegistration(GetRegistrationRequest.getDefaultInstance()).getState();
	}

	RegistrationState completeLogin() {
		return core.prepare(stub).completeLogin(CompleteLoginRequest.getDefaultInstance()).getState();
	}

}
