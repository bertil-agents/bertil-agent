package bertil.agent.env;

import bertil.agent.exceptions.BackendException;
import bertil.agent.utils.StringUtil;

import java.util.LinkedHashMap;
import java.util.Map;

// Reads and checks the BERTIL_AGENT_* environment variables; a required one that is missing or invalid stops the server at startup.
public class EnvironmentVariablesService {

    private static final String BERTIL_AGENT_WEBSERVER_PORT = "BERTIL_AGENT_WEBSERVER_PORT";
    private static final String BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN = "BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN";
    private static final String BERTIL_AGENT_WEBSERVER_AUTH_TOKEN = "BERTIL_AGENT_WEBSERVER_AUTH_TOKEN";
    private static final String BERTIL_AGENT_DESCRIPTION = "BERTIL_AGENT_DESCRIPTION";
    private static final String BERTIL_AGENT_MODEL_NAME = "BERTIL_AGENT_MODEL_NAME";
    private static final String BERTIL_AGENT_MODEL_EFFORT = "BERTIL_AGENT_MODEL_EFFORT";
    private static final String BERTIL_AGENT_INITIAL_PROMPT = "BERTIL_AGENT_INITIAL_PROMPT";
    // Followed by a number from 1 to 50, one shell command per variable
    private static final String BERTIL_AGENT_STARTUP_COMMAND_PREFIX = "BERTIL_AGENT_STARTUP_COMMAND_";
    // The lowest and highest numbers that are read
    private static final int BERTIL_AGENT_STARTUP_COMMAND_FIRST = 1;
    private static final int BERTIL_AGENT_STARTUP_COMMAND_LAST = 50;

    public EnvironmentVariablesService() {
    }

    // The shell commands to run once at startup, from BERTIL_AGENT_STARTUP_COMMAND_1 up to BERTIL_AGENT_STARTUP_COMMAND_50, in that order.
    // Every number is checked, so one that is not set (or blank) is skipped and gaps are allowed; empty when none is set.
    public Map<String, String> getBertilStartupCommands() {
        Map<String, String> commands = new LinkedHashMap<>();
        for (int number = BERTIL_AGENT_STARTUP_COMMAND_FIRST; number <= BERTIL_AGENT_STARTUP_COMMAND_LAST; number++) {
            String name = BERTIL_AGENT_STARTUP_COMMAND_PREFIX + number;
            String value = System.getenv(name);
            if (!StringUtil.isEmpty(value)) {
                commands.put(name, value.trim());
            }
        }
        return commands;
    }

    // The first prompt Claude Code gets when the server starts, or null when it is not set (or blank), in which case it only runs a quick health check.
    public String getAgentInitialPrompt() {
        String value = System.getenv(BERTIL_AGENT_INITIAL_PROMPT);
        return StringUtil.isEmpty(value) ? null : value.trim();
    }

    // The model every Claude Code run uses: an alias such as "opus" or "sonnet", or a full model name; required.
    public String getAgentModelName() throws BackendException {
        return getRequired(BERTIL_AGENT_MODEL_NAME).trim();
    }

    // The effort every Claude Code run uses: "low", "medium", "high", "xhigh" or "max", depending on the model; required.
    public String getAgentModelEffort() throws BackendException {
        return getRequired(BERTIL_AGENT_MODEL_EFFORT).trim();
    }

    // A short human-readable description of what this agent is for, shown by the status endpoint; required.
    public String getAgentDescription() throws BackendException {
        return getRequired(BERTIL_AGENT_DESCRIPTION).trim();
    }

    // The secret every request must send as "Authorization: Bearer <token>"; required, so the server is never open without one.
    public String getWebserverAuthToken() throws BackendException {
        return getRequired(BERTIL_AGENT_WEBSERVER_AUTH_TOKEN).trim();
    }

    // The one origin browsers may call the server from, such as "https://app.example.com"; required.
    // It must start with "http://" or "https://", so "*" (any origin) is not allowed.
    public String getWebserverCORSAllowedOrigin() throws BackendException {
        String value = getRequired(BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN).trim();
        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            BackendException exception = new BackendException("Environment variable \"" + BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN + "\" must be one origin starting with \"http://\" or \"https://\", such as \"https://app.example.com\".");
            exception.addMetadata("value", value);
            throw exception;
        }
        return value;
    }

    // The port the HTTP server listens on; required and must be a number.
    public int getWebserverPort() throws BackendException {
        String value = getRequired(BERTIL_AGENT_WEBSERVER_PORT);
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            BackendException backendException = new BackendException("Environment variable \"" + BERTIL_AGENT_WEBSERVER_PORT + "\" is not a valid integer.");
            backendException.addMetadata("value", value);
            throw backendException;
        }
    }

    // Returns the variable's value, or fails when it is not set or blank.
    private String getRequired(String name) throws BackendException {
        String value = System.getenv(name);
        if (StringUtil.isEmpty(value)) {
            throw new BackendException("Environment variable \"" + name + "\" is not set.");
        }
        return value;
    }

}
