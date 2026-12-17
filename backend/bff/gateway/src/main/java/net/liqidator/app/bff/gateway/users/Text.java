package net.liqidator.app.bff.gateway.users;

/** The core sends an empty string for a name that is not set. */
final class Text {

	private Text() {
	}

	static String blankToNull(String value) {
		return value.isEmpty() ? null : value;
	}

}
