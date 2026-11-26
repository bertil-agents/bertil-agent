package bertil.agent.web;

import bertil.agent.configuration.Configuration;
import bertil.agent.utils.JSONUtil;
import io.undertow.server.HttpServerExchange;
import io.undertow.util.Headers;
import io.undertow.util.HttpString;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

// Sends the one response of a request, with the CORS headers when the request comes from the allowed origin.
public class ExchangeOutput {

    private static final int STATUS_OK = 200;
    private static final int STATUS_BAD_REQUEST = 400;
    private static final int STATUS_UNAUTHORIZED = 401;
    private static final int STATUS_INTERNAL_ERROR = 500;

    private final Configuration configuration;
    private final String requestOrigin;
    private final HttpServerExchange exchange;
    private final OutputStream out;

    private boolean outputSent;

    public ExchangeOutput(
            Configuration configuration,
            String requestOrigin,
            HttpServerExchange exchange
    ) {
        this.configuration = configuration;
        this.requestOrigin = requestOrigin;
        this.exchange = exchange;
        this.out = exchange.getOutputStream();
        this.outputSent = false;
    }

    public void send200String(String content) {
        this.sendString(STATUS_OK, ContentType.TXT, content);
    }

    public void send200JSON(Object object) {
        this.sendString(STATUS_OK, ContentType.JSON, JSONUtil.toString(object));
    }

    public void sendBadRequest(String message) {
        this.sendString(STATUS_BAD_REQUEST, ContentType.TXT, message);
    }

    // A 401 with "WWW-Authenticate: Bearer", which tells the client which kind of token is expected.
    public void send401Unauthorized(String message) {
        exchange.getResponseHeaders().put(Headers.WWW_AUTHENTICATE, "Bearer");
        this.sendString(STATUS_UNAUTHORIZED, ContentType.TXT, message);
    }

    public void send500InternalError(String message) {
        this.sendString(STATUS_INTERNAL_ERROR, ContentType.TXT, message);
    }

    // Writes the full response and closes the stream; a failure here means the client went away.
    private void sendString(int status, ContentType contentType, String content) {
        try {
            this.appendHeaders(status, contentType);
            out.write(content.getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.close();
            outputSent = true;
        } catch (Throwable throwable) {
            throw new IOExceptionWhileSendingToClient(throwable.getMessage());
        }
    }

    // Sets status, content type and, for cross-origin requests, the CORS headers.
    private void appendHeaders(int status, ContentType contentType) {
        exchange.setStatusCode(status);
        exchange.getResponseHeaders().put(Headers.CONTENT_TYPE, contentType.getMime() + "; charset=UTF-8");

        if (requestOrigin == null) {
            return;
        }

        // Only an exact match with the one allowed origin gets the CORS headers
        String allowedOrigin = configuration.getWebserverCORSAllowedOrigin();
        if (allowedOrigin.equals(requestOrigin)) {
            exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Origin"), allowedOrigin);
            // Authorization has to be listed, or browsers refuse to send the Bearer token
            exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Headers"), "Content-Type, Authorization");
            exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Methods"), "GET, POST, OPTIONS");
            exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Credentials"), "true");
            exchange.getResponseHeaders().put(new HttpString("Vary"), "Origin");
        } else {
            exchange.getResponseHeaders().put(new HttpString("X-Failed-Cors-RequestOrigin"), requestOrigin);
        }
    }

    public boolean isOutputSent() {
        return this.outputSent;
    }

    // Thrown when the response could not be written, which almost always means the client already went away.
    public static class IOExceptionWhileSendingToClient extends RuntimeException {

        public IOExceptionWhileSendingToClient(String message) {
            super(message);
        }

    }

}
