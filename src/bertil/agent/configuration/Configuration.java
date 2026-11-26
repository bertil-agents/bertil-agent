package bertil.agent.configuration;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

// Everything configurable, read once from the environment variables in Main and passed to whoever needs it.
public class Configuration {

    // The port the HTTP server listens on
    private final int webserverPort;
    // The one exact origin browsers may call the server from, such as "https://app.example.com"
    private final String webserverCORSAllowedOrigin;
    // The secret every request must send as "Authorization: Bearer <token>"
    private final String webserverAuthToken;
    // A short human-readable description of what this agent is for
    private final String agentDescription;
    // The model every Claude Code run uses, such as "opus" or a full model name
    private final String agentModelName;
    // The effort every Claude Code run uses, such as "medium"
    private final String agentModelEffort;
    // The first prompt Claude Code gets when the server starts; null when not set
    private final String agentInitialPrompt;
    // The shell commands Main runs once at startup, in order, keyed by their environment variable name; empty when none are set
    private final Map<String, String> bertilStartupCommands;

    public Configuration(
            int webserverPort,
            String webserverCORSAllowedOrigin,
            String webserverAuthToken,
            String agentDescription,
            String agentModelName,
            String agentModelEffort,
            String agentInitialPrompt,
            Map<String, String> bertilStartupCommands
    ) {
        this.agentInitialPrompt = agentInitialPrompt;
        this.bertilStartupCommands = Collections.unmodifiableMap(new LinkedHashMap<>(bertilStartupCommands));
        this.webserverPort = webserverPort;
        this.webserverCORSAllowedOrigin = webserverCORSAllowedOrigin;
        this.webserverAuthToken = webserverAuthToken;
        this.agentDescription = agentDescription;
        this.agentModelName = agentModelName;
        this.agentModelEffort = agentModelEffort;
    }

    public String getAgentInitialPrompt() {
        return this.agentInitialPrompt;
    }

    public Map<String, String> getBertilStartupCommands() {
        return this.bertilStartupCommands;
    }

    public String getAgentModelName() {
        return this.agentModelName;
    }

    public String getAgentModelEffort() {
        return this.agentModelEffort;
    }

    public String getAgentDescription() {
        return this.agentDescription;
    }

    public int getWebserverPort() {
        return this.webserverPort;
    }

    public String getWebserverCORSAllowedOrigin() {
        return this.webserverCORSAllowedOrigin;
    }

    public String getWebserverAuthToken() {
        return this.webserverAuthToken;
    }
}
