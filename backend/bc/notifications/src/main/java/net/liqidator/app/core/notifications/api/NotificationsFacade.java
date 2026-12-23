package net.liqidator.app.core.notifications.api;

/**
 * Public interface of the Notifications bounded context, which owns delivery and
 * templates (BUSINESS/NOTIFICATIONS-001). Other BCs do not call it: they publish a
 * command of this package, such as {@link SendEmailVerificationCodeV1}, which is saved
 * with their own change and delivered later (TECHNOLOGY-023).
 */
public interface NotificationsFacade {

	/**
	 * The bounded context's module name, matching its Spring Modulith module identifier.
	 */
	String name();

	/**
	 * Sends the email now, over the network, so never inside a database transaction. Does
	 * nothing for an expired code or an address the mail server rejects for good.
	 * Repeating it sends the email again.
	 *
	 * <p>
	 * Any other failure is thrown and may be repeated; its message has no personal data.
	 */
	void sendEmailVerificationCode(SendEmailVerificationCodeV1 command);

}
