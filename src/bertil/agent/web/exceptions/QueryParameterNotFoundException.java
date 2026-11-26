package bertil.agent.web.exceptions;

import bertil.agent.exceptions.ControlledException;

public class QueryParameterNotFoundException extends ControlledException {

    public QueryParameterNotFoundException(String message) {
        super(message);
    }

}
