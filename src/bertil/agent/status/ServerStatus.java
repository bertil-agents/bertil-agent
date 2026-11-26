package bertil.agent.status;

// Where the server is in its life: INITIALIZING -> INITIALIZING_STARTUP_COMMANDS -> CLAUDE_STARTING -> CLAUDE_IDLE <-> CLAUDE_WORKING, or CLAUDE_FAIL.
public enum ServerStatus {

    // The server is starting up and is not ready yet
    INITIALIZING,

    // The BERTIL_AGENT_STARTUP_COMMAND_x commands are running; a failed command is logged and the next one still runs
    INITIALIZING_STARTUP_COMMANDS,

    // Claude Code is being checked with a tiny test prompt, or is working on BERTIL_AGENT_INITIAL_PROMPT
    CLAUDE_STARTING,

    // The startup check failed (for example a wrong API key, no login, no network, or "claude" not on the PATH); see the log
    CLAUDE_FAIL,

    // Claude Code is idle and ready to receive a prompt
    CLAUDE_IDLE,

    // Claude Code is working on a prompt
    CLAUDE_WORKING

}
