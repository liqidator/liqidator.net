package app.core.authorization.application;

import app.core.authorization.api.AuthorizationFacade;
import org.springframework.stereotype.Service;

@Service
class DefaultAuthorizationFacade implements AuthorizationFacade {

	public String name() {
		return "authorization";
	}

}
