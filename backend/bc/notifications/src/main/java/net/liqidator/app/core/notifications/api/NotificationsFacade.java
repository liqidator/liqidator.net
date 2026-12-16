package net.liqidator.app.core.notifications.api;

/**
 * Public interface of the Notifications bounded context, which owns delivery
 * (BUSINESS/NOTIFICATIONS-001).
 * <p>
 * Placeholder: no capabilities are exposed yet. Guarantees, failure conditions, whether
 * delivery is synchronous or asynchronous, and transaction behavior must be documented
 * here when operations are added.
 */
public interface NotificationsFacade {

	/**
	 * The bounded context's module name, matching its Spring Modulith module identifier.
	 */
	String name();

}
