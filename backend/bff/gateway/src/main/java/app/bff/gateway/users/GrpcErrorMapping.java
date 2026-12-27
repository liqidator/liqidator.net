package app.bff.gateway.users;

import io.grpc.StatusRuntimeException;
import java.util.List;
import app.bff.gateway.core.SessionExpiredException;
import app.bff.gateway.page.Problems;
import app.bff.gateway.page.ValidationProblem;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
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
			case INVALID_ARGUMENT -> Problems.of(HttpStatus.BAD_REQUEST, "The core rejected the request");
			case NOT_FOUND -> Problems.of(HttpStatus.NOT_FOUND, "No such user");
			case FAILED_PRECONDITION ->
				Problems.business(HttpStatus.CONFLICT, "The created user was deleted", "userDeleted");
			case ALREADY_EXISTS -> Problems.business(HttpStatus.UNPROCESSABLE_CONTENT,
					"The idempotency key was used for a different request", "idempotencyKeyReused");
			case ABORTED -> Problems.requestInProgress("The first request is still running");
			case DEADLINE_EXCEEDED -> Problems.coreTimeout();
			// UNAUTHENTICATED included: the session is valid, so the BFF-core link is at
			// fault; a 401 would loop the login.
			default -> Problems.coreFailed();
		};
	}

	@ExceptionHandler(SessionExpiredException.class)
	ProblemDetail sessionExpired(SessionExpiredException e) {
		return Problems.noSession();
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail invalid(MethodArgumentNotValidException e) {
		return ValidationProblem.of(e);
	}

	@ExceptionHandler({ BadRequestException.class, HttpMessageNotReadableException.class,
			MissingServletRequestParameterException.class })
	ProblemDetail badRequest(Exception e) {
		return ValidationProblem.malformed();
	}

	@ExceptionHandler(MissingRequestHeaderException.class)
	ProblemDetail missingHeader(MissingRequestHeaderException e) {
		return idempotencyKey("idempotencyKeyMissing", "is required"); // the only
																		// required header
	}

	@ExceptionHandler(InvalidIdempotencyKeyException.class)
	ProblemDetail invalidIdempotencyKey(InvalidIdempotencyKeyException e) {
		return idempotencyKey("idempotencyKeyInvalid", "must be a UUID");
	}

	private static ProblemDetail idempotencyKey(String code, String message) {
		var problem = ValidationProblem.malformed();
		problem.setProperty("errors", List
			.of(new ValidationProblem.FieldProblem(UserManagementPageController.IDEMPOTENCY_KEY, code, message)));
		return problem;
	}

}
