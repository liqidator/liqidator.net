package net.liqidator.app.bff.gateway.page;

/** How far the BFF got with an action (ARCHITECTURE-014). */
public enum ActionStatus {

	/** Done. */
	COMPLETED,

	/** Accepted; the work continues after the response. */
	ACCEPTED

}
