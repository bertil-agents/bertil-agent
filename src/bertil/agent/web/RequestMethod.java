package bertil.agent.web;

import bertil.agent.exceptions.ControlledException;

public enum RequestMethod {

    HEAD,
    GET,
    POST,
    OPTIONS;

    // Parses an HTTP method name; any other method fails with HTTP 400.
    public static RequestMethod get(String s) throws ControlledException {
        switch (s.toUpperCase()) {
            case "HEAD": {
                return RequestMethod.HEAD;
            }
            case "GET": {
                return RequestMethod.GET;
            }
            case "POST": {
                return RequestMethod.POST;
            }
            case "OPTIONS": {
                return RequestMethod.OPTIONS;
            }
        }
        throw new ControlledException("Unknown request method \"" + s + "\".");
    }

}
