package net.liqidator.app.core.identity.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/** The six digits that prove an email address belongs to the person who entered it. */
public record VerificationCode(String value) {

	private static final Pattern SIX_DIGITS = Pattern.compile("[0-9]{6}");

	private static final int POSSIBLE_CODES = 1_000_000;

	private static final SecureRandom RANDOM = new SecureRandom();

	/**
	 * @throws IllegalArgumentException if this is not six digits
	 */
	public VerificationCode {
		if (value == null || !SIX_DIGITS.matcher(value).matches()) {
			throw new IllegalArgumentException("the code is not six digits");
		}
	}

	public static VerificationCode random() {
		return new VerificationCode("%06d".formatted(RANDOM.nextInt(POSSIBLE_CODES)));
	}

	/**
	 * What is stored. It only keeps the code from being read by accident: six digits can
	 * be tried out. The real protection is the short validity, the limits and the login
	 * session.
	 */
	public String hashFor(UUID registrationId) {
		try {
			var hash = MessageDigest.getInstance("SHA-256")
				.digest((registrationId + ":" + value).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java platform has it
		}
	}

	@Override
	public String toString() {
		return "VerificationCode[***]";
	}

}
