package net.liqidator.app.core.authorization.internal;

import net.liqidator.app.core.authorization.AuthorizationFacade;
import org.springframework.stereotype.Service;

@Service
class DefaultAuthorizationFacade implements AuthorizationFacade {

	public String name() {
		return "authorization";
	}

}
