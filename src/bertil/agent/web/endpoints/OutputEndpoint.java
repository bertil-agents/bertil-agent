package bertil.agent.web.endpoints;

import bertil.agent.claude.ClaudeCodeInstance;
import bertil.agent.claude.ClaudeCodeResponse;
import bertil.agent.exceptions.BackendException;
import bertil.agent.exceptions.ControlledException;
import bertil.agent.utils.DateUtil;
import bertil.agent.utils.NumberUtil;
import bertil.agent.web.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OutputEndpoint extends AbstractEndpoint {

    private final ClaudeCodeInstance claudeCodeInstance;

    public OutputEndpoint(ClaudeCodeInstance claudeCodeInstance) {
        this.claudeCodeInstance = claudeCodeInstance;
    }

    // Returns {"responses": [...]} with every response in the conversation so far, oldest first; empty before the first one has finished.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        if (connectionData.getRequestMethod() != RequestMethod.POST) {
            throw new ControlledException("Use POST.");
        }

        List<Map<String, Object>> responses = new ArrayList<>();
        for (ClaudeCodeResponse response : this.claudeCodeInstance.getResponses()) {
            responses.add(toJSON(response));
        }

        Map<String, Object> json = new HashMap<>();
        json.put("responses", responses);

        output.send200JSON(json);

    }

    // One response as JSON. Values are strings like in the status endpoint, and errors is a list.
    // Gson leaves out null values, so missing ones become "" or an empty list to keep every key present.
    private static Map<String, Object> toJSON(ClaudeCodeResponse response) {
        Map<String, Object> json = new HashMap<>();
        json.put("generated", DateUtil.toISO8601UTC(response.getGeneratedUTC()));
        json.put("input", orEmpty(response.getInput()));
        json.put("type", orEmpty(response.getType()));
        json.put("subtype", orEmpty(response.getSubtype()));
        json.put("isError", Boolean.toString(response.isError()));
        json.put("result", orEmpty(response.getResult()));
        json.put("sessionID", orEmpty(response.getSessionID()));
        json.put("turns", Integer.toString(response.getNumTurns()));
        json.put("durationMS", Long.toString(response.getDurationMS()));
        json.put("cost", NumberUtil.toPlainString(response.getTotalCostUSD(), 8));
        json.put("errors", response.getErrors() == null ? List.of() : response.getErrors());
        return json;
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

}
