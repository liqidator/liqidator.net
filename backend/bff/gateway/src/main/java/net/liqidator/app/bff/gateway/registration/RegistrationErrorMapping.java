package net.liqidator.app.bff.gateway.registration;

import io.grpc.StatusRuntimeException;
import net.liqidator.app.bff.gateway.core.SessionExpiredException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns failures of the page "registration" into the HTTP errors of its contract. */
@RestControllerAdvice(assignableTypes = RegistrationPageController.class)
class RegistrationErrorMapping {

	@ExceptionHandler(StatusRuntimeException.class)
	ProblemDetail grpc(StatusRuntimeException e) {
		return switch (e.getStatus().getCode()) {
			case ABORTED -> {
				var problem = problem(HttpStatus.CONFLICT, "The registration is still running");
				problem.setProperty("code", "requestInProgress");
				yield problem;
			}
			case DEADLINE_EXCEEDED -> problem(HttpStatus.GATEWAY_TIMEOUT, "The core did not answer in time");
			// UNAUTHENTICATED included, as for the users pages: a 401 would loop the
			// login.
			default -> problem(HttpStatus.BAD_GATEWAY, "The core failed or refused the call");
		};
	}

	@ExceptionHandler(UnknownStateException.class)
	ProblemDetail unknownState(UnknownStateException e) {
		return problem(HttpStatus.BAD_GATEWAY, "The core failed or refused the call");
	}

	@ExceptionHandler(SessionExpiredException.class)
	ProblemDetail sessionExpired(SessionExpiredException e) {
		return problem(HttpStatus.UNAUTHORIZED, "No valid session");
	}

	private static ProblemDetail problem(HttpStatus status, String title) {
		var problem = ProblemDetail.forStatus(status);
		problem.setTitle(title);
		return problem;
	}

}
