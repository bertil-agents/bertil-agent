package bertil.agent.web.endpoints;

import bertil.agent.exceptions.BackendException;
import bertil.agent.web.AbstractEndpoint;
import bertil.agent.web.ConnectionData;
import bertil.agent.web.ExchangeOutput;
import bertil.agent.web.RequestData;

public class UptimeEndpoint extends AbstractEndpoint {

    // Answers "ok", so a load balancer or container health check can see that the server is up.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        output.send200String("ok");

    }

}
