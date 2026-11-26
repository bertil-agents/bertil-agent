package bertil.agent.web.endpoints;

import bertil.agent.Main;
import bertil.agent.claude.ClaudeCodeInstance;
import bertil.agent.configuration.Configuration;
import bertil.agent.exceptions.BackendException;
import bertil.agent.status.CurrentGlobalStatus;
import bertil.agent.utils.DateUtil;
import bertil.agent.utils.NumberUtil;
import bertil.agent.web.AbstractEndpoint;
import bertil.agent.web.ConnectionData;
import bertil.agent.web.ExchangeOutput;
import bertil.agent.web.RequestData;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

public class StatusEndpoint extends AbstractEndpoint {

    private final Configuration configuration;
    private final CurrentGlobalStatus currentGlobalStatus;
    private final LocalDateTime serverStartedUTC;
    private final ClaudeCodeInstance claudeCodeInstance;

    public StatusEndpoint(
            Configuration configuration,
            CurrentGlobalStatus currentGlobalStatus,
            LocalDateTime serverStartedUTC,
            ClaudeCodeInstance claudeCodeInstance
    ) {
        this.configuration = configuration;
        this.currentGlobalStatus = currentGlobalStatus;
        this.serverStartedUTC = serverStartedUTC;
        this.claudeCodeInstance = claudeCodeInstance;
    }

    // Returns the version, agent description, model name and effort, initial prompt, current server status, start time and Claude Code's total turns and cost as JSON, for example
    // {"version":"2","description":"Reviews pull requests","modelName":"opus","modelEffort":"medium","initialPrompt":"","status":"CLAUDE_IDLE","started":"2026-11-16T11:54:27Z","turns":"3","cost":"0.012345"}.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        Map<String, String> json = new HashMap<>();
        json.put("version", Main.VERSION);
        json.put("description", this.configuration.getAgentDescription());
        json.put("modelName", this.configuration.getAgentModelName());
        json.put("modelEffort", this.configuration.getAgentModelEffort());
        // "" when BERTIL_AGENT_INITIAL_PROMPT is not set, like the other missing values the endpoints return
        String initialPrompt = this.configuration.getAgentInitialPrompt();
        json.put("initialPrompt", initialPrompt == null ? "" : initialPrompt);
        json.put("status", this.currentGlobalStatus.get().name());
        json.put("started", DateUtil.toISO8601UTC(this.serverStartedUTC));
        json.put("turns", Integer.toString(this.claudeCodeInstance.getTurns()));
        // Rounded to 8 decimals, which is as precise as Claude Code reports it, to drop float noise; written out in full, never as "2.5754E-4"
        json.put("cost", NumberUtil.toPlainString(this.claudeCodeInstance.getCost(), 8));

        output.send200JSON(json);

    }

}
