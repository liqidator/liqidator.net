package net.liqidator.app.core.identity.internal;

import net.liqidator.app.core.identity.IdentityFacade;
import org.springframework.stereotype.Service;

@Service
class DefaultIdentityFacade implements IdentityFacade {

	public String name() {
		return "identity";
	}

}
