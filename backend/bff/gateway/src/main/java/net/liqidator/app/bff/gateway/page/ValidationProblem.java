package net.liqidator.app.bff.gateway.page;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;

/** The validation error of ARCHITECTURE-014. */
public final class ValidationProblem {

	private ValidationProblem() {
	}

	/** One entry per violation; no message repeats what the caller sent. */
	public static ProblemDetail of(MethodArgumentNotValidException e) {
		var problem = malformed();
		problem.setProperty("errors",
				e.getBindingResult()
					.getFieldErrors()
					.stream()
					.map(error -> new FieldProblem(error.getField(), code(error.getCode()), error.getDefaultMessage()))
					.toList());
		return problem;
	}

	public static ProblemDetail malformed() {
		var problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
		problem.setTitle("The request is malformed");
		return problem;
	}

	/**
	 * The constraint's name in camelCase: EmailAddress gives emailAddress, UUID gives
	 * uuid.
	 */
	private static String code(String constraint) {
		return constraint.equals("UUID") ? "uuid"
				: Character.toLowerCase(constraint.charAt(0)) + constraint.substring(1);
	}

	/** One entry of {@code errors}. */
	public record FieldProblem(String field, String code, String message) {
	}

}
