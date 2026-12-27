package app.bff.gateway.page;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** The errors of ARCHITECTURE-014 that several pages answer with. */
public final class Problems {

	public static final String NO_SESSION = "No valid session";

	private Problems() {
	}

	public static ProblemDetail of(HttpStatus status, String title) {
		var problem = ProblemDetail.forStatus(status);
		problem.setTitle(title);
		return problem;
	}

	/**
	 * A business error.
	 * @param code tells the client which one, as named in the contract
	 */
	public static ProblemDetail business(HttpStatus status, String title, String code) {
		var problem = of(status, title);
		problem.setProperty("code", code);
		return problem;
	}

	public static ProblemDetail noSession() {
		return of(HttpStatus.UNAUTHORIZED, NO_SESSION);
	}

	/** The first request is still running; repeating it is safe (ARCHITECTURE-016). */
	public static ProblemDetail requestInProgress(String title) {
		return business(HttpStatus.CONFLICT, title, "requestInProgress");
	}

	public static ProblemDetail coreTimeout() {
		return of(HttpStatus.GATEWAY_TIMEOUT, "The core did not answer in time");
	}

	public static ProblemDetail coreFailed() {
		return of(HttpStatus.BAD_GATEWAY, "The core failed or refused the call");
	}

}
