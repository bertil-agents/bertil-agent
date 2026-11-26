package bertil.agent.process;

import bertil.agent.exceptions.BackendException;
import bertil.agent.log.LogService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

// Runs external commands (such as the "claude" CLI) and logs each command line before it runs.
public class ProcessService {

    private final LogService logService;

    public ProcessService(LogService logService) {
        this.logService = logService;
    }

    // Runs a command with every argument given separately, so arguments may contain spaces, quotes and colons.
    // First writes the input (if any) to the process's stdin, which is always closed so the program does not wait forever.
    // With failOnExitCode true, a non-zero exit code throws with the stderr output; with false, stdout is returned even when
    // the process fails, for programs that report their errors there.
    public String exec(List<String> command, String input, boolean failOnExitCode) throws BackendException {

        // Only the command line is logged, not stdin (where the prompt goes)
        this.logService.log(ProcessService.class, "Running command: " + toCommandLine(command));

        Process process = null;

        try {

            ProcessBuilder processBuilder = new ProcessBuilder(command);
            process = processBuilder.start();

            try (OutputStream stdin = process.getOutputStream()) {
                if (input != null) {
                    stdin.write(input.getBytes(StandardCharsets.UTF_8));
                }
            }

            // The output has to be read before waiting for the process to finish, since a process
            // that fills up its output buffer stops and waits until something reads from it
            String standard = getOutput(process.getInputStream());
            String error = getOutput(process.getErrorStream());

            int result = process.waitFor();

            if (failOnExitCode && result != 0) {
                throw new BackendException("The command failed with exit code " + result + ": " + error);
            }

            return standard;

        } catch (IOException | InterruptedException exception) {
            throw new BackendException(exception);
        } finally {
            closeAndDestroy(process);
        }

    }

    // Runs one command line with "sh", so it can use pipes, "&&" and environment variables such as "$GH_TOKEN".
    // The shell expands the variables itself, so the log only shows their names, never their values (secrets stay out of the log).
    // The command line goes to sh on stdin rather than as a "-c" argument, since on Windows Java mangles double quotes inside arguments.
    // Returns stdout and stderr together, in the order they were written, and fails on a non-zero exit code with that output.
    public String execShell(String commandLine) throws BackendException {

        this.logService.log(ProcessService.class, "Running shell command: " + commandLine);

        Process process = null;

        try {

            ProcessBuilder processBuilder = new ProcessBuilder("sh");
            processBuilder.redirectErrorStream(true);
            process = processBuilder.start();

            // Closing stdin after the command line ends the script, so sh exits once the command is done
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write((commandLine + "\n").getBytes(StandardCharsets.UTF_8));
            }

            String output = getOutput(process.getInputStream());

            int result = process.waitFor();

            if (result != 0) {
                BackendException exception = new BackendException("The command failed with exit code " + result + ".");
                exception.addMetadata("output", output);
                throw exception;
            }

            return output;

        } catch (IOException | InterruptedException exception) {
            throw new BackendException(exception);
        } finally {
            closeAndDestroy(process);
        }

    }

    // Joins the arguments into one readable command line, quoting any argument that is empty or contains spaces or quotes.
    private static String toCommandLine(List<String> command) {
        List<String> parts = new ArrayList<>();
        for (String argument : command) {
            if (argument.isEmpty() || argument.contains(" ") || argument.contains("\"")) {
                parts.add("\"" + argument.replace("\"", "\\\"") + "\"");
            } else {
                parts.add(argument);
            }
        }
        return String.join(" ", parts);
    }

    // Closes the process's streams and kills it, so no process or file handle is left behind, whatever happened.
    private static void closeAndDestroy(Process process) {

        if (process == null) {
            return;
        }

        try {
            process.getInputStream().close();
            process.getErrorStream().close();
            process.getOutputStream().close();
        } catch (IOException exception) {
            // There is nothing useful to do if the streams cannot be closed
        }

        // Make sure the process is killed and cleaned up
        process.destroy();

    }

    // Reads a stream to its end as UTF-8 text.
    private static String getOutput(InputStream inputStream) throws IOException {
        return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
    }

}
