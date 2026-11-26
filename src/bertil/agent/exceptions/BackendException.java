package bertil.agent.exceptions;

import java.util.HashMap;
import java.util.Map;

// The general error type; its metadata is printed with the exception when it is logged.
public class BackendException extends Exception {

    private final Map<String, String> metadata;

    public BackendException(Throwable throwable) {
        this(throwable.getMessage());
    }

    public BackendException(Throwable throwable, Map<String, String> metadata) {
        this(throwable.getMessage(), metadata);
    }

    public BackendException(String message) {
        this(message, new HashMap<>());
    }

    public BackendException(String message, Map<String, String> metadata) {
        super(message);
        this.metadata = new HashMap<>(metadata);
    }

    public void addMetadata(String key, String value) {
        this.metadata.put(key, value);
    }

    public Map<String, String> getMetadata() {
        return this.metadata;
    }

}
