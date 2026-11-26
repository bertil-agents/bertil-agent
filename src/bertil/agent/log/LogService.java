package bertil.agent.log;

import bertil.agent.exceptions.BackendException;
import bertil.agent.utils.DateUtil;
import bertil.agent.utils.FileUtil;
import org.apache.commons.lang3.exception.ExceptionUtils;

import java.nio.file.Path;
import java.util.Map;

// Logs timestamped UTC lines to stdout and to this session's log file.
public class LogService {

    private final String logFilePath;

    // Every log line goes to stdout and is also appended to logs/<sessionID>.txt (the folder is created if needed).
    public LogService(String sessionID) {
        this.logFilePath = Path.of("logs", sessionID + ".txt").toAbsolutePath().toString();
    }

    public void log(Class<?> c, String message) {
        log(c.getSimpleName(), message);
    }

    // Writes one timestamped line to stdout and the session's log file; synchronized so lines from different threads don't interleave in the file.
    private synchronized void log(String author, String message) {
        String line = "[" + DateUtil.toYYYYMMDDHHMMSS(DateUtil.nowUTC()) + "] [" + author + "] " + message;
        System.out.println(line);
        try {
            FileUtil.appendFile(this.logFilePath, line + "\n");
        } catch (BackendException exception) {
            // Can't log this through the log file itself, so it only goes to stderr
            System.err.println("Could not write to the log file \"" + this.logFilePath + "\": " + exception.getMessage());
        }
    }

    public void exception(BackendException exception) {
        exception(exception, exception.getMetadata());
    }

    public void exception(Throwable exception) {
        exception(exception, null);
    }

    // Logs the exception message and stack trace once, followed by any metadata.
    private void exception(Throwable exception, Map<String, String> metadata) {
        String message = ExceptionUtils.getMessage(exception) + "\n\n" + ExceptionUtils.getStackTrace(exception);
        if (metadata != null) {
            message += "\n\nmetadata:" + metadata;
        }
        this.log("Exception", message);
    }
}
