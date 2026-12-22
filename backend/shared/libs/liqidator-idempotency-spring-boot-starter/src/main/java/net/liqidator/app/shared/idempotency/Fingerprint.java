package net.liqidator.app.shared.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Fingerprint of a request's values, so that the values themselves are not stored. */
public final class Fingerprint {

	private Fingerprint() {
	}

	/**
	 * SHA-256 over the values in the given order, as 64 lower-case hex characters. Each
	 * value is preceded by its length, so moving characters between values changes the
	 * result. Null differs from an empty string.
	 */
	public static String of(String... values) {
		var digest = sha256();
		for (var value : values) {
			var bytes = (value != null) ? value.getBytes(StandardCharsets.UTF_8) : new byte[0];
			var length = (value != null) ? bytes.length : -1;
			digest.update((length + ":").getBytes(StandardCharsets.UTF_8));
			digest.update(bytes);
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java platform has SHA-256
		}
	}

}
