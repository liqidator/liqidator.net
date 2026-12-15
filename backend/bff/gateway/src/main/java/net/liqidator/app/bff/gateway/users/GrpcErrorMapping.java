package net.liqidator.app.bff.gateway.users;

import io.grpc.StatusRuntimeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** One place that turns the core's gRPC status and the session state into the HTTP errors of the contract. */
@RestControllerAdvice(assignableTypes = UsersController.class)
class GrpcErrorMapping {

    @ExceptionHandler(StatusRuntimeException.class)
    ProblemDetail grpc(StatusRuntimeException e) {
        return switch (e.getStatus().getCode()) {
            case INVALID_ARGUMENT -> problem(HttpStatus.BAD_REQUEST, "The core rejected the request");
            case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "No such user");
            case FAILED_PRECONDITION -> problem(HttpStatus.CONFLICT, "The user of this registration was deleted");
            case DEADLINE_EXCEEDED -> problem(HttpStatus.GATEWAY_TIMEOUT, "The core did not answer in time");
            // UNAUTHENTICATED included: the session is valid, so the BFF-core link is at fault; a 401 would loop the login.
            default -> problem(HttpStatus.BAD_GATEWAY, "The core failed or refused the call");
        };
    }

    @ExceptionHandler(SessionExpiredException.class)
    ProblemDetail sessionExpired(SessionExpiredException e) {
        return problem(HttpStatus.UNAUTHORIZED, "No valid session");
    }

    @ExceptionHandler({BadRequestException.class, HttpMessageNotReadableException.class})
    ProblemDetail badRequest(Exception e) {
        return problem(HttpStatus.BAD_REQUEST, "The request is malformed");
    }

    private static ProblemDetail problem(HttpStatus status, String title) {
        var problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        return problem;
    }
}
