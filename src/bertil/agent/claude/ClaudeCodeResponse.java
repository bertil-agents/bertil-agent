package bertil.agent.claude;

import java.time.LocalDateTime;
import java.util.List;

// The parts of the JSON that "claude --print --output-format json" prints that we use.
// JSONUtil.parseSnakeCase maps the snake_case JSON keys to these camelCase fields.
public class ClaudeCodeResponse {

    private String type;
    private String subtype;
    private boolean isError;
    private String result;
    private String sessionID;
    private int numTurns;
    private long durationMS;
    private double totalCostUSD;
    // Only set when the run failed, for example "Reached maximum number of turns (1000)"
    private List<String> errors;

    // When we received the response, in UTC; set by us, not by Claude Code (transient, so Gson leaves it alone)
    private transient LocalDateTime generatedUTC;

    // The prompt this response answers; set by us, not by Claude Code
    private transient String input;

    // Used by Gson when it parses Claude Code's JSON
    ClaudeCodeResponse() {
    }

    // A failed response made by us, for a run where Claude Code printed no JSON at all (such as "claude" missing from the PATH).
    static ClaudeCodeResponse failed(String input, String error, LocalDateTime generatedUTC) {
        ClaudeCodeResponse response = new ClaudeCodeResponse();
        response.input = input;
        response.isError = true;
        response.errors = List.of(error);
        response.generatedUTC = generatedUTC;
        return response;
    }

    void setGeneratedUTC(LocalDateTime generatedUTC) {
        this.generatedUTC = generatedUTC;
    }

    void setInput(String input) {
        this.input = input;
    }

    public String getInput() {
        return this.input;
    }

    public LocalDateTime getGeneratedUTC() {
        return this.generatedUTC;
    }

    public String getType() {
        return this.type;
    }

    public String getSubtype() {
        return this.subtype;
    }

    public boolean isError() {
        return this.isError;
    }

    public String getResult() {
        return this.result;
    }

    public String getSessionID() {
        return this.sessionID;
    }

    public int getNumTurns() {
        return this.numTurns;
    }

    public long getDurationMS() {
        return this.durationMS;
    }

    public double getTotalCostUSD() {
        return this.totalCostUSD;
    }

    public List<String> getErrors() {
        return this.errors;
    }

}
