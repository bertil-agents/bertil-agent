package bertil.agent.web;

import bertil.agent.exceptions.BackendException;

// One API operation, chosen by the "method" query parameter.
public abstract class AbstractEndpoint {

    // Handles the request and must send exactly one response through the output.
    public abstract void perform(
            ConnectionData connectionData,
            RequestData requestData,
            ExchangeOutput output
    ) throws BackendException;

}
