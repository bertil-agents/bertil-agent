package bertil.agent.web;

import bertil.agent.configuration.Configuration;
import bertil.agent.exceptions.BackendException;
import bertil.agent.exceptions.ControlledException;
import bertil.agent.log.LogService;
import bertil.agent.utils.StringUtil;
import bertil.agent.utils.UUIDUtil;
import io.undertow.Undertow;
import io.undertow.UndertowOptions;
import io.undertow.server.HttpHandler;
import io.undertow.server.HttpServerExchange;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

// The HTTP server: checks CORS, the Bearer token and the request ID, then hands each request to its endpoint.
public class WebServerService implements HttpHandler {

    private final Configuration configuration;
    private final LogService logService;
    private final EndpointsService endpointsService;

    public WebServerService(
            Configuration configuration,
            LogService logService,
            EndpointsService endpointsService
    ) {
        this.configuration = configuration;
        this.logService = logService;
        this.endpointsService = endpointsService;
    }

    // Starts Undertow on all interfaces with this class as the request handler.
    public void start() {

        // Undertow defaults to 2 MB, which is too small for large post bodies
        long maxRequestEntitySizeInBytes = 20L * 1024 * 1024;

        // This has to be 0.0.0.0 (all network interfaces), not 127.0.0.1: the server runs in a Docker container, and Docker's
        // port publishing forwards traffic to the container's network interface, so a server listening only on the container's
        // loopback would not be reachable from outside the container. Who may connect is decided by how the port is published.
        Undertow server = Undertow.builder()
                .addHttpListener(this.configuration.getWebserverPort(), "0.0.0.0")
                .setServerOption(UndertowOptions.MAX_ENTITY_SIZE, maxRequestEntitySizeInBytes)
                .setHandler(this).build();
        server.start();

        this.logService.log(WebServerService.class, "Web server is now running on port \"" + this.configuration.getWebserverPort() + "\".");
    }

    // Whether the request has "Authorization: Bearer <BERTIL_AGENT_WEBSERVER_AUTH_TOKEN>". The token itself is never logged.
    private boolean isAuthorized(HttpServerExchange httpServerExchange) {
        String header = httpServerExchange.getRequestHeaders().getFirst("Authorization");
        String prefix = "Bearer ";
        if (header == null || !header.startsWith(prefix)) {
            return false;
        }
        byte[] givenToken = header.substring(prefix.length()).trim().getBytes(StandardCharsets.UTF_8);
        byte[] expectedToken = this.configuration.getWebserverAuthToken().getBytes(StandardCharsets.UTF_8);
        // MessageDigest.isEqual takes the same time wherever the tokens differ, so the token can't be guessed from response times
        return MessageDigest.isEqual(givenToken, expectedToken);
    }

    // Routes a request to its endpoint by the "method" query parameter and maps exceptions to HTTP status codes.
    @Override
    public void handleRequest(HttpServerExchange httpServerExchange) {

        // Blocking I/O is not allowed on the I/O thread, so reschedule on a worker thread first
        if (httpServerExchange.isInIoThread()) {
            httpServerExchange.dispatch(this);
            return;
        }

        // Required before reading the request body or writing the response as plain streams
        httpServerExchange.startBlocking();

        String requestOrigin = httpServerExchange.getRequestHeaders().getFirst("Origin");
        if ("null".equals(requestOrigin) || StringUtil.isEmpty(requestOrigin)) {
            requestOrigin = null;
        }

        ExchangeOutput exchangeOutput;
        try {
            exchangeOutput = new ExchangeOutput(
                    configuration,
                    requestOrigin,
                    httpServerExchange
            );
        } catch (Exception exception) {
            this.logService.exception(exception);
            return;
        }

        try {

            ConnectionData connectionData = new ConnectionData(httpServerExchange);

            // If it is OPTIONS, it is a CORS check; browsers send it without the Authorization header, so it must pass without the token
            if (connectionData.getRequestMethod() == RequestMethod.OPTIONS) {
                exchangeOutput.send200String("ok");
                return;
            }

            if ("/robots.txt".equals(connectionData.getPath())) {
                exchangeOutput.send200String("User-agent: *\nDisallow: /\n");
                return;
            }

            // Every endpoint needs the token; checked before the body is read, so an unauthorized caller can't make us read up to 20 MB
            if (!this.isAuthorized(httpServerExchange)) {
                this.logService.log(WebServerService.class, "Unauthorized request from \"" + connectionData.getClientRemoteAddress() + "\".");
                exchangeOutput.send401Unauthorized("Missing or wrong \"Authorization: Bearer <token>\" header.");
                return;
            }

            String postString = new String(httpServerExchange.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

            RequestData requestData = new RequestData(httpServerExchange.getQueryParameters(), postString);

            String method = requestData.getQueryParameter("method", "Method is missing");

            String requestID = requestData.getQueryParameter("rid", "Request ID is missing.");
            if (!UUIDUtil.valid(requestID)) {
                throw new ControlledException("Request ID \"" + requestID + "\" is invalid.");
            }

            this.logService.log(WebServerService.class, "Got endpoint method \"" + method + "\" from \"" + connectionData.getClientRemoteAddress() + "\".");

            AbstractEndpoint endpoint = endpointsService.getByMethod(method);
            if (endpoint == null) {
                throw new ControlledException("Unknown method \"" + method + "\".");
            }

            endpoint.perform(
                    connectionData,
                    requestData,
                    exchangeOutput
            );

            if (!exchangeOutput.isOutputSent()) {
                throw new BackendException("Endpoint \"" + method + "\" did not send an output.");
            }

        } catch (ControlledException exception) {
            exchangeOutput.sendBadRequest(exception.getMessage());
        } catch (ExchangeOutput.IOExceptionWhileSendingToClient exception) {
            // The client went away before the response was written (closed tab, aborted request, etc.).
            // That is not a server error, so do not report it, and do not try to send anything back on a dead connection.
            this.logService.log(WebServerService.class, "Client disconnected before the response could be sent: " + exception.getMessage());
        } catch (BackendException exception) {
            exception.addMetadata("sourceAddress", httpServerExchange.getSourceAddress().toString());
            exception.addMetadata("requestMethod", httpServerExchange.getRequestMethod().toString());
            exception.addMetadata("requestQueryString", httpServerExchange.getQueryString());
            exception.addMetadata("hostName", httpServerExchange.getHostName());
            exception.addMetadata("userAgent", httpServerExchange.getRequestHeaders().getFirst("User-Agent"));
            this.logService.exception(exception);
            exchangeOutput.send500InternalError("Unexpected error. Please inform the server administrator.");
        } catch (Throwable exception) {
            // Undertow errors caused by the client (it hung up, or sent too large a body) are answered as bad requests, not server errors
            String[] knownErrors = new String[]{
                    "UT000128: Remote peer closed connection before all data could be read",
                    "UT000020: Connection terminated as request was larger than",
            };
            for (String knownError : knownErrors) {
                if (exception.getMessage() != null && exception.getMessage().contains(knownError)) {
                    this.logService.exception(exception);
                    exchangeOutput.sendBadRequest(exception.getMessage());
                    return;
                }
            }
            this.logService.exception(exception);
            exchangeOutput.send500InternalError("Critical error.");
        }

    }

}
