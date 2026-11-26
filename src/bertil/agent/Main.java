package bertil.agent;

import bertil.agent.claude.ClaudeCodeInstance;
import bertil.agent.configuration.Configuration;
import bertil.agent.env.EnvironmentVariablesService;
import bertil.agent.exceptions.BackendException;
import bertil.agent.log.LogService;
import bertil.agent.process.ProcessService;
import bertil.agent.status.CurrentGlobalStatus;
import bertil.agent.status.ServerStatus;
import bertil.agent.utils.DateUtil;
import bertil.agent.utils.UUIDUtil;
import bertil.agent.web.EndpointsService;
import bertil.agent.web.WebServerService;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;

// Wires every service together by hand and starts the server.
public class Main {

    // A plain integer, bumped for every release (released as releases/bertil_agent_<VERSION>.jar)
    public static final String VERSION = "3";

    public static void main(String[] args) throws BackendException {

        // When the server was started, in UTC
        LocalDateTime serverStartedUTC = DateUtil.nowUTC();

        // A new random ID for this run of the server; LogService writes everything it logs to logs/<sessionID>.txt
        String sessionID = System.currentTimeMillis() + "_" + UUIDUtil.generate();

        LogService logService = new LogService(
                sessionID
        );

        // Starts as INITIALIZING and stays so until everything below is up
        CurrentGlobalStatus currentGlobalStatus = new CurrentGlobalStatus(
                logService,
                ServerStatus.INITIALIZING
        );

        logService.log(Main.class, "Starting Bertil Agent \"" + VERSION + "\".");
        logService.log(Main.class, "Bertil session ID is \"" + sessionID + "\".");

        EnvironmentVariablesService environmentVariablesService = new EnvironmentVariablesService();

        Configuration configuration = new Configuration(
                environmentVariablesService.getWebserverPort(),
                environmentVariablesService.getWebserverCORSAllowedOrigin(),
                environmentVariablesService.getWebserverAuthToken(),
                environmentVariablesService.getAgentDescription(),
                environmentVariablesService.getAgentModelName(),
                environmentVariablesService.getAgentModelEffort(),
                environmentVariablesService.getAgentInitialPrompt(),
                environmentVariablesService.getBertilStartupCommands()
        );

        ProcessService processService = new ProcessService(
                logService
        );

        ClaudeCodeInstance claudeCodeInstance = new ClaudeCodeInstance(
                logService,
                processService,
                currentGlobalStatus,
                configuration.getAgentModelName(),
                configuration.getAgentModelEffort(),
                configuration.getAgentInitialPrompt(),
                // The most turns and the highest cost in USD that one prompt may use
                1000,
                100.0,
                Path.of("claude-settings.json").toAbsolutePath().toString()
        );

        EndpointsService endpointsService = new EndpointsService(
                configuration,
                currentGlobalStatus,
                serverStartedUTC,
                claudeCodeInstance
        );

        WebServerService webServerService = new WebServerService(
                configuration,
                logService,
                endpointsService
        );

        // Started as early as possible: everything above only builds objects, the slow work (running commands) comes after
        webServerService.start();

        runStartupCommands(logService, processService, currentGlobalStatus, configuration.getBertilStartupCommands());

        // Runs after the web server is up, so the status endpoint can already show CLAUDE_STARTING and then CLAUDE_IDLE or CLAUDE_FAIL
        claudeCodeInstance.start();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logService.log(Main.class, "Shutdown hook initiated.");
        }));

    }

    // Runs the BERTIL_AGENT_STARTUP_COMMAND_x commands (keyed by variable name) once, in order, each through "sh", for setup that differs per container (installing a tool, cloning repositories, logging in to a CLI).
    // A failed command is logged and the next one still runs; a step that depends on another is chained with "&&" inside one command.
    // The status is INITIALIZING_STARTUP_COMMANDS while they run; claudeCodeInstance.start() moves it on to CLAUDE_STARTING afterwards.
    private static void runStartupCommands(LogService logService, ProcessService processService, CurrentGlobalStatus currentGlobalStatus, Map<String, String> commands) {
        if (commands.isEmpty()) {
            logService.log(Main.class, "No BERTIL_AGENT_STARTUP_COMMAND_x is set, so no startup commands are run.");
            return;
        }
        currentGlobalStatus.set(ServerStatus.INITIALIZING_STARTUP_COMMANDS);
        for (Map.Entry<String, String> command : commands.entrySet()) {
            String name = command.getKey();
            try {
                String output = processService.execShell(command.getValue()).trim();
                logService.log(Main.class, name + " succeeded. Output:\n" + output);
            } catch (BackendException exception) {
                logService.log(Main.class, name + " failed.");
                logService.exception(exception);
            }
        }
    }

}
