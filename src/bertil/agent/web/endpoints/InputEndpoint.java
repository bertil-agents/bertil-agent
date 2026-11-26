package bertil.agent.web.endpoints;

import bertil.agent.claude.ClaudeCodeInstance;
import bertil.agent.exceptions.BackendException;
import bertil.agent.exceptions.ControlledException;
import bertil.agent.status.CurrentGlobalStatus;
import bertil.agent.web.*;

import java.util.HashMap;
import java.util.Map;

public class InputEndpoint extends AbstractEndpoint {

    private final ClaudeCodeInstance claudeCodeInstance;
    private final CurrentGlobalStatus currentGlobalStatus;

    public InputEndpoint(ClaudeCodeInstance claudeCodeInstance, CurrentGlobalStatus currentGlobalStatus) {
        this.claudeCodeInstance = claudeCodeInstance;
        this.currentGlobalStatus = currentGlobalStatus;
    }

    // Takes a POST body {"text": "..."}, sends the text to Claude Code as a prompt and returns right away with the new status.
    // Fails with HTTP 400 if Claude Code is not CLAUDE_IDLE (busy, starting or failed).
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        if (connectionData.getRequestMethod() != RequestMethod.POST) {
            throw new ControlledException("Use POST with a JSON body {\"text\": \"...\"}.");
        }

        String text = requestData.getPostData("text", "The JSON body needs a \"text\".");

        this.claudeCodeInstance.input(text);

        Map<String, String> json = new HashMap<>();
        json.put("status", this.currentGlobalStatus.get().name());

        output.send200JSON(json);

    }

}
