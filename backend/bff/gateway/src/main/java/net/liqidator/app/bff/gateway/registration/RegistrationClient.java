package net.liqidator.app.bff.gateway.registration;

import net.liqidator.app.bff.gateway.core.CoreCalls;
import net.liqidator.app.contracts.identity.v1.CompleteLoginRequest;
import net.liqidator.app.contracts.identity.v1.GetRegistrationRequest;
import net.liqidator.app.contracts.identity.v1.GetRegistrationResponse;
import net.liqidator.app.contracts.identity.v1.IdentityServiceGrpc.IdentityServiceBlockingStub;
import net.liqidator.app.contracts.identity.v1.RegistrationRefusal;
import net.liqidator.app.contracts.identity.v1.RegistrationState;
import net.liqidator.app.contracts.identity.v1.SubmitCodeRequest;
import net.liqidator.app.contracts.identity.v1.SubmitEmailRequest;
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

	GetRegistrationResponse registration() {
		return core.prepare(stub).getRegistration(GetRegistrationRequest.getDefaultInstance());
	}

	RegistrationState completeLogin() {
		return core.prepare(stub).completeLogin(CompleteLoginRequest.getDefaultInstance()).getState();
	}

	/**
	 * @throws RefusedException if no code may be sent now
	 */
	void submitEmail(String email) {
		var response = core.prepare(stub).submitEmail(SubmitEmailRequest.newBuilder().setEmail(email).build());
		requireNotRefused(response.getRefusal());
	}

	/**
	 * @throws RefusedException if the code does not count
	 */
	RegistrationState submitCode(String code) {
		var response = core.prepare(stub).submitCode(SubmitCodeRequest.newBuilder().setCode(code).build());
		requireNotRefused(response.getRefusal());
		return response.getState();
	}

	private static void requireNotRefused(RegistrationRefusal refusal) {
		if (refusal != RegistrationRefusal.REGISTRATION_REFUSAL_UNSPECIFIED) {
			throw new RefusedException(refusal);
		}
	}

}
