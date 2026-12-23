package net.liqidator.app.bff.gateway.registration;

import io.grpc.StatusRuntimeException;
import net.liqidator.app.bff.gateway.core.SessionExpiredException;
import net.liqidator.app.bff.gateway.page.ValidationProblem;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns failures of the page "registration" into the HTTP errors of its contract. */
@RestControllerAdvice(assignableTypes = RegistrationPageController.class)
class RegistrationErrorMapping {

	@ExceptionHandler(StatusRuntimeException.class)
	ProblemDetail grpc(StatusRuntimeException e) {
		return switch (e.getStatus().getCode()) {
			case INVALID_ARGUMENT -> ValidationProblem.malformed();
			case ABORTED -> business("The registration is still running", "requestInProgress");
			case DEADLINE_EXCEEDED -> problem(HttpStatus.GATEWAY_TIMEOUT, "The core did not answer in time");
			// UNAUTHENTICATED included, as for the users pages: a 401 would loop the
			// login.
			default -> problem(HttpStatus.BAD_GATEWAY, "The core failed or refused the call");
		};
	}

	@ExceptionHandler(RefusedException.class)
	ProblemDetail refused(RefusedException e) {
		return switch (e.reason()) {
			case REGISTRATION_REFUSAL_CODE_WRONG -> business("The code is wrong", "codeWrong");
			case REGISTRATION_REFUSAL_CODE_EXPIRED -> business("The code has expired", "codeExpired");
			case REGISTRATION_REFUSAL_TOO_MANY_ATTEMPTS -> business("The code was wrong too often", "tooManyAttempts");
			case REGISTRATION_REFUSAL_RESEND_TOO_SOON ->
				business("A code was sent less than a minute ago", "resendTooSoon");
			case REGISTRATION_REFUSAL_TOO_MANY_CODES -> business("Too many codes were sent", "tooManyCodes");
			case REGISTRATION_REFUSAL_UNSPECIFIED, UNRECOGNIZED -> unknownState(new UnknownStateException());
		};
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail invalid(MethodArgumentNotValidException e) {
		return ValidationProblem.of(e);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ProblemDetail unreadable(HttpMessageNotReadableException e) {
		return ValidationProblem.malformed();
	}

	@ExceptionHandler(UnknownStateException.class)
	ProblemDetail unknownState(UnknownStateException e) {
		return problem(HttpStatus.BAD_GATEWAY, "The core failed or refused the call");
	}

	@ExceptionHandler(SessionExpiredException.class)
	ProblemDetail sessionExpired(SessionExpiredException e) {
		return problem(HttpStatus.UNAUTHORIZED, "No valid session");
	}

	private static ProblemDetail business(String title, String code) {
		var problem = problem(HttpStatus.CONFLICT, title);
		problem.setProperty("code", code);
		return problem;
	}

	private static ProblemDetail problem(HttpStatus status, String title) {
		var problem = ProblemDetail.forStatus(status);
		problem.setTitle(title);
		return problem;
	}

}
