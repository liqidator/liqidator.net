package net.liqidator.app.bff.gateway.users;

/** The session has no usable access token any more (never logged in, or the refresh was refused). */
class SessionExpiredException extends RuntimeException {
    SessionExpiredException(Throwable cause) {
        super("The session has no usable access token", cause);
    }
}
