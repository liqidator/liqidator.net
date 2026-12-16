package net.liqidator.app.core.authorization.api;

/**
 * Public interface of the Authorization bounded context, which owns permissions
 * (BUSINESS/AUTHORIZATION-001) and, for now, the temporary user-management rule
 * (BUSINESS/AUTHORIZATION-002).
 * <p>
 * Placeholder: no capabilities are exposed yet. Guarantees, failure conditions and
 * transaction behavior must be documented here when operations are added.
 */
public interface AuthorizationFacade {

	/**
	 * The bounded context's module name, matching its Spring Modulith module identifier.
	 */
	String name();

}
