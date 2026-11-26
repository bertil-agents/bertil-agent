package bertil.agent.web;

import bertil.agent.exceptions.BackendException;
import bertil.agent.utils.StringUtil;
import io.undertow.server.HttpServerExchange;

// The request method, path and client address of a request.
public class ConnectionData {

    private final RequestMethod requestMethod;
    private final String path;
    private final String clientRemoteAddress;

    public ConnectionData(HttpServerExchange request) throws BackendException {
        this.requestMethod = RequestMethod.get(request.getRequestMethod().toString());
        this.path = request.getRelativePath();
        this.clientRemoteAddress = initClientRemoteAddress(request);
    }

    // Uses the first X-Forwarded-For address when behind a proxy, otherwise the socket address.
    private String initClientRemoteAddress(HttpServerExchange exchange) {
        String forwarded = exchange.getRequestHeaders().getFirst("X-Forwarded-For");
        if (!StringUtil.isEmpty(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return exchange.getSourceAddress().getAddress().getHostAddress();
    }

    public String getClientRemoteAddress() {
        return this.clientRemoteAddress;
    }

    public String getPath() {
        return this.path;
    }

    public RequestMethod getRequestMethod() {
        return this.requestMethod;
    }

}
