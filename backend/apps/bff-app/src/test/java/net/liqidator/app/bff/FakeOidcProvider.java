package net.liqidator.app.bff;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The parts of an OIDC provider the BFF uses without a browser: discovery and the token endpoint (refresh). */
final class FakeOidcProvider {
    private final HttpServer server;
    private final String issuer;

    /** Bodies of the requests that reached the token endpoint. */
    final List<String> tokenRequests = new CopyOnWriteArrayList<>();
    volatile String nextAccessToken = "refreshed-access-token";
    volatile boolean rejectRefresh;

    FakeOidcProvider() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        issuer = "http://localhost:" + server.getAddress().getPort() + "/realms/test";
        server.createContext("/realms/test/.well-known/openid-configuration", x -> json(x, 200, discovery()));
        server.createContext("/realms/test/jwks", x -> json(x, 200, "{\"keys\":[]}"));
        server.createContext("/realms/test/token", this::token);
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
    }

    String issuer() {
        return issuer;
    }

    String endSessionEndpoint() {
        return issuer + "/logout";
    }

    void reset() {
        tokenRequests.clear();
        nextAccessToken = "refreshed-access-token";
        rejectRefresh = false;
    }

    private String discovery() {
        return """
                {"issuer":"%1$s","authorization_endpoint":"%1$s/authorize","token_endpoint":"%1$s/token",
                 "jwks_uri":"%1$s/jwks","end_session_endpoint":"%1$s/logout","userinfo_endpoint":"%1$s/userinfo",
                 "response_types_supported":["code"],"subject_types_supported":["public"],
                 "id_token_signing_alg_values_supported":["RS256"],
                 "grant_types_supported":["authorization_code","refresh_token"]}"""
                .formatted(issuer);
    }

    private void token(HttpExchange exchange) throws IOException {
        tokenRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        if (rejectRefresh) {
            json(exchange, 400, "{\"error\":\"invalid_grant\"}");
        } else {
            json(exchange, 200, ("{\"access_token\":\"%s\",\"token_type\":\"Bearer\",\"expires_in\":300,"
                    + "\"refresh_token\":\"refresh-2\",\"scope\":\"openid\"}").formatted(nextAccessToken));
        }
    }

    private static void json(HttpExchange exchange, int status, String body) throws IOException {
        var bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
