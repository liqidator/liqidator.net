package net.liqidator.app.bff.gateway.users;

/** The message never repeats what the caller sent (it may be personal data). */
class BadRequestException extends RuntimeException {
    BadRequestException(String message) {
        super(message);
    }
}
