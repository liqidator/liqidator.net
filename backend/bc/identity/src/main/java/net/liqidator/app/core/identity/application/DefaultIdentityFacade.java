package net.liqidator.app.core.identity.application;

import net.liqidator.app.core.identity.api.IdentityFacade;
import org.springframework.stereotype.Service;

@Service
class DefaultIdentityFacade implements IdentityFacade {

	public String name() {
		return "identity";
	}

}
