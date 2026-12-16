package net.liqidator.app.core.identity.api;

/**
 * Public interface of the Identity bounded context, which owns external-provider links
 * and login and registration concerns, kept separate from Users (BUSINESS/IDENTITY-001).
 * <p>
 * Placeholder: no capabilities are exposed yet. Guarantees, failure conditions and
 * transaction behavior must be documented here when operations are added.
 */
public interface IdentityFacade {

	/**
	 * The bounded context's module name, matching its Spring Modulith module identifier.
	 */
	String name();

}
