package bertil.agent.web;

import bertil.agent.claude.ClaudeCodeInstance;
import bertil.agent.configuration.Configuration;
import bertil.agent.status.CurrentGlobalStatus;
import bertil.agent.web.endpoints.InputEndpoint;
import bertil.agent.web.endpoints.OutputEndpoint;
import bertil.agent.web.endpoints.StatusEndpoint;
import bertil.agent.web.endpoints.UptimeEndpoint;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

// Every endpoint, keyed by the value of the "method" query parameter that selects it.
public class EndpointsService {

    private final Map<String, AbstractEndpoint> endpoints;

    public EndpointsService(
            Configuration configuration,
            CurrentGlobalStatus currentGlobalStatus,
            LocalDateTime serverStartedUTC,
            ClaudeCodeInstance claudeCodeInstance
    ) {
        this.endpoints = new HashMap<>();
        this.endpoints.put("uptime", new UptimeEndpoint());
        this.endpoints.put("status", new StatusEndpoint(configuration, currentGlobalStatus, serverStartedUTC, claudeCodeInstance));
        this.endpoints.put("input", new InputEndpoint(claudeCodeInstance, currentGlobalStatus));
        this.endpoints.put("output", new OutputEndpoint(claudeCodeInstance));
    }

    public AbstractEndpoint getByMethod(String method) {
        return this.endpoints.get(method);
    }

}
