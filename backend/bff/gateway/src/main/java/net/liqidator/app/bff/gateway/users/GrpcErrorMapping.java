package net.liqidator.app.bff.gateway.users;

import io.grpc.StatusRuntimeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * One place that turns the core's gRPC status and the session state into the HTTP errors
 * of the contract.
 */
@RestControllerAdvice(assignableTypes = { UserManagementPageController.class, UserDetailPageController.class })
class GrpcErrorMapping {

	@ExceptionHandler(StatusRuntimeException.class)
	ProblemDetail grpc(StatusRuntimeException e) {
		return switch (e.getStatus().getCode()) {
			case INVALID_ARGUMENT -> problem(HttpStatus.BAD_REQUEST, "The core rejected the request");
			case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "No such user");
			case FAILED_PRECONDITION -> registrationDeleted();
			case DEADLINE_EXCEEDED -> problem(HttpStatus.GATEWAY_TIMEOUT, "The core did not answer in time");
			// UNAUTHENTICATED included: the session is valid, so the BFF-core link is at
			// fault; a 401 would loop the login.
			default -> problem(HttpStatus.BAD_GATEWAY, "The core failed or refused the call");
		};
	}

	@ExceptionHandler(SessionExpiredException.class)
	ProblemDetail sessionExpired(SessionExpiredException e) {
		return problem(HttpStatus.UNAUTHORIZED, "No valid session");
	}

	/** One entry per violation; no message repeats what the caller sent. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail invalid(MethodArgumentNotValidException e) {
		var problem = problem(HttpStatus.BAD_REQUEST, "The request is malformed");
		problem.setProperty("errors",
				e.getBindingResult()
					.getFieldErrors()
					.stream()
					.map(error -> new FieldProblem(error.getField(), code(error.getCode()), error.getDefaultMessage()))
					.toList());
		return problem;
	}

	@ExceptionHandler({ BadRequestException.class, HttpMessageNotReadableException.class,
			MissingServletRequestParameterException.class })
	ProblemDetail badRequest(Exception e) {
		return problem(HttpStatus.BAD_REQUEST, "The request is malformed");
	}

	private static ProblemDetail registrationDeleted() {
		var problem = problem(HttpStatus.CONFLICT, "The user of this registration was deleted");
		problem.setProperty("code", "registrationDeleted");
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

	private record FieldProblem(String field, String code, String message) {
	}

	private static ProblemDetail problem(HttpStatus status, String title) {
		var problem = ProblemDetail.forStatus(status);
		problem.setTitle(title);
		return problem;
	}

}
