package bertil.agent.exceptions;

// An expected, user-facing error; the web layer answers it with HTTP 400 and its message.
public class ControlledException extends BackendException {

    public ControlledException(String message) {
        super(message);
    }

}
