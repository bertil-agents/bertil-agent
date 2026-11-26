package bertil.agent.claude;

import bertil.agent.exceptions.BackendException;
import bertil.agent.exceptions.ControlledException;
import bertil.agent.log.LogService;
import bertil.agent.process.ProcessService;
import bertil.agent.status.CurrentGlobalStatus;
import bertil.agent.status.ServerStatus;
import bertil.agent.utils.DateUtil;
import bertil.agent.utils.JSONUtil;
import bertil.agent.utils.NumberUtil;

import java.util.ArrayList;
import java.util.List;

// Wraps the "claude" command line tool, which is expected to be on the PATH.
// Every prompt runs "claude --print" with JSON output; the session ID from the first response is
// passed with "--resume" on later prompts, so they continue the same conversation.
public class ClaudeCodeInstance {

    private final LogService logService;
    private final ProcessService processService;
    private final CurrentGlobalStatus currentGlobalStatus;
    private final String modelName;
    private final String modelEffort;
    private final String initialPrompt;
    private final int maxTurns;
    private final double maxBudgetUSD;
    private final String settingsFilePath;

    // Null until the first prompt has been answered; volatile since it is written on the background input thread
    private volatile String sessionID;

    // Every response in the real conversation, oldest first (the initial prompt included, the health check not); guarded by synchronized
    private final List<ClaudeCodeResponse> responses;

    // Totals over every "claude" run since the server started, the startup check included; Claude Code reports both per run
    private int turns;
    private double cost;

    // modelName: an alias such as "opus" or "sonnet", or a full model name.
    // modelEffort: "low", "medium", "high", "xhigh" or "max"; which levels exist depends on the model.
    // initialPrompt: sent by start() as the first message of the conversation; null means start() only runs a health check.
    // maxTurns and maxBudgetUSD: limits per prompt; the budget is Claude Code's own estimate.
    // settingsFilePath: a Claude Code settings JSON file with the permissions, used instead of the user's own settings.
    public ClaudeCodeInstance(
            LogService logService,
            ProcessService processService,
            CurrentGlobalStatus currentGlobalStatus,
            String modelName,
            String modelEffort,
            String initialPrompt,
            int maxTurns,
            double maxBudgetUSD,
            String settingsFilePath
    ) {
        this.logService = logService;
        this.processService = processService;
        this.currentGlobalStatus = currentGlobalStatus;
        this.modelName = modelName;
        this.modelEffort = modelEffort;
        this.initialPrompt = initialPrompt;
        this.maxTurns = maxTurns;
        this.maxBudgetUSD = maxBudgetUSD;
        this.settingsFilePath = settingsFilePath;
        this.sessionID = null;
        this.responses = new ArrayList<>();
        this.turns = 0;
        this.cost = 0;
    }

    // Adds one run's turns and cost to the totals; synchronized since runs finish on the background thread while web threads read the totals.
    private synchronized void addUsage(ClaudeCodeResponse response) {
        this.turns += response.getNumTurns();
        this.cost += response.getTotalCostUSD();
    }

    // The total number of turns since the server started.
    public synchronized int getTurns() {
        return this.turns;
    }

    // The total cost in USD since the server started, by Claude Code's own estimate (with a Claude plan login it is usage, not money charged).
    public synchronized double getCost() {
        return this.cost;
    }

    // Checks that Claude Code actually works (CLI on the PATH, working authentication, network, and the configured model and effort).
    // With an initial prompt, that prompt is the check and becomes the first message of the real conversation;
    // without one, a tiny test prompt runs in its own throwaway session instead.
    // The status is CLAUDE_STARTING while it runs (however long the initial prompt takes), then CLAUDE_IDLE on success or CLAUDE_FAIL on failure.
    // Not synchronized: holding the lock through a long initial prompt would block the status and output endpoints.
    public void start() {
        this.currentGlobalStatus.set(ServerStatus.CLAUDE_STARTING);
        try {
            if (this.initialPrompt == null) {
                this.throwIfError(this.run("Reply with just the word ok.", null));
            } else {
                this.runInitialPrompt();
            }
            this.currentGlobalStatus.set(ServerStatus.CLAUDE_IDLE);
        } catch (BackendException exception) {
            this.logService.exception(exception);
            this.currentGlobalStatus.set(ServerStatus.CLAUDE_FAIL);
        }
    }

    // Runs the initial prompt as the first message of the conversation, like any input.
    // Its response is stored even when the run fails, so method=output can show why the status is CLAUDE_FAIL.
    private void runInitialPrompt() throws BackendException {
        this.logService.log(ClaudeCodeInstance.class, "INPUT (initial prompt):\n" + this.initialPrompt);
        this.throwIfError(this.runInConversation(this.initialPrompt));
    }

    // Starts a prompt in the background and returns right away; the response is read later with getResponses().
    // Only works while the status is CLAUDE_IDLE: it atomically moves it to CLAUDE_WORKING, so two inputs can never run at once.
    public void input(String prompt) throws ControlledException {
        if (!this.currentGlobalStatus.compareAndSet(ServerStatus.CLAUDE_IDLE, ServerStatus.CLAUDE_WORKING)) {
            throw new ControlledException("Claude Code is not ready for input; the status is " + this.currentGlobalStatus.get().name() + ".");
        }
        this.logService.log(ClaudeCodeInstance.class, "INPUT:\n" + prompt);
        new Thread(() -> this.runInput(prompt), "claude-code-input").start();
    }

    // Runs one prompt on the background thread and sets the status back to CLAUDE_IDLE, even if it fails.
    private void runInput(String prompt) {
        try {
            this.runInConversation(prompt);
        } finally {
            this.currentGlobalStatus.set(ServerStatus.CLAUDE_IDLE);
        }
    }

    // Runs a prompt in the real conversation and adds its response to the list.
    // A run where Claude Code printed no JSON at all is added as a failed response made by us, so every prompt gets exactly one response.
    private ClaudeCodeResponse runInConversation(String prompt) {
        ClaudeCodeResponse response;
        try {
            response = this.run(prompt, this.sessionID);
            response.setInput(prompt);
            // Kept even for a failed run (such as hitting --max-turns), so the next prompt can continue the conversation
            this.sessionID = response.getSessionID();
        } catch (BackendException exception) {
            this.logService.exception(exception);
            response = ClaudeCodeResponse.failed(prompt, "Claude Code failed: " + exception.getMessage(), DateUtil.nowUTC());
        }
        this.addResponse(response);
        this.logService.log(ClaudeCodeInstance.class, "OUTPUT:\n" + toOutputText(response));
        return response;
    }

    // Appends a response to the conversation; synchronized since the output endpoint reads the list from web threads.
    private synchronized void addResponse(ClaudeCodeResponse response) {
        this.responses.add(response);
    }

    // A copy of every response in the conversation so far, oldest first; empty before the first one has finished.
    public synchronized List<ClaudeCodeResponse> getResponses() {
        return List.copyOf(this.responses);
    }

    // The text to show for a response: Claude's answer, or for a failed run its error text (such as "Reached maximum number of turns").
    private static String toOutputText(ClaudeCodeResponse response) {
        if (response.getResult() != null) {
            return response.getResult();
        }
        if (response.getErrors() != null) {
            return String.join("\n", response.getErrors());
        }
        return "";
    }

    // Throws when Claude Code reported that the run failed.
    private void throwIfError(ClaudeCodeResponse response) throws BackendException {
        if (response.isError()) {
            BackendException exception = new BackendException("Claude Code responded with an error.");
            exception.addMetadata("subtype", response.getSubtype());
            exception.addMetadata("result", response.getResult());
            exception.addMetadata("errors", String.valueOf(response.getErrors()));
            throw exception;
        }
    }

    // Runs "claude" once for the prompt and turns its JSON output into a response; resumeSessionID is null for a new session.
    private ClaudeCodeResponse run(String prompt, String resumeSessionID) throws BackendException {

        List<String> command = new ArrayList<>();
        command.add("claude");
        command.add("--print");
        command.add("--output-format");
        command.add("json");
        command.add("--model");
        command.add(this.modelName);
        command.add("--effort");
        command.add(this.modelEffort);
        command.add("--max-turns");
        command.add(String.valueOf(this.maxTurns));
        command.add("--max-budget-usd");
        command.add(String.valueOf(this.maxBudgetUSD));
        // Our settings file decides the permissions; the user's personal settings are skipped, so their rules do not mix in
        command.add("--settings");
        command.add(this.settingsFilePath);
        command.add("--setting-sources");
        command.add("project");
        // Nobody can answer a permission prompt, so an action the settings file does not allow is denied instead of asked about
        command.add("--permission-prompts");
        command.add("none");
        if (resumeSessionID != null) {
            command.add("--resume");
            command.add(resumeSessionID);
        }

        // The prompt goes in through standard input, so it does not need to be escaped as an argument.
        // The exit code is not checked, since a failed run (such as hitting --max-turns) exits with 1 and explains why in the JSON.
        String output = this.processService.exec(command, prompt, false);

        // The full JSON exactly as Claude Code printed it, including the fields ClaudeCodeResponse leaves out (usage, permission denials and so on)
        this.logService.log(ClaudeCodeInstance.class, "Raw response:\n" + output.trim());

        ClaudeCodeResponse response = JSONUtil.parseSnakeCase(output, ClaudeCodeResponse.class);
        if (response == null) {
            BackendException exception = new BackendException("Claude Code returned no output.");
            exception.addMetadata("output", output);
            throw exception;
        }

        response.setGeneratedUTC(DateUtil.nowUTC());
        this.addUsage(response);

        this.logService.log(ClaudeCodeInstance.class, "Prompt finished in session \"" + response.getSessionID() + "\" with subtype \"" + response.getSubtype() + "\" after " + response.getNumTurns() + " turns, " + response.getDurationMS() + " ms and $" + NumberUtil.toPlainString(response.getTotalCostUSD(), 8) + ".");

        return response;
    }

}
