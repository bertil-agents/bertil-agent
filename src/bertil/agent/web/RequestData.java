package bertil.agent.web;

import bertil.agent.exceptions.BackendException;
import bertil.agent.exceptions.ControlledException;
import bertil.agent.utils.JSONUtil;
import bertil.agent.utils.StringUtil;
import bertil.agent.web.exceptions.QueryParameterNotFoundException;

import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

// The query parameters and the JSON object post body of a request.
public class RequestData {

    private final Map<String, Deque<String>> qps;
    private final Map<String, Object> postDataMap;

    public RequestData(Map<String, Deque<String>> qps, String postBody) throws BackendException {
        this.qps = qps;
        this.postDataMap = new HashMap<>();
        // Only a JSON object body is parsed; anything else is ignored.
        if (!StringUtil.isEmpty(postBody) && postBody.startsWith("{")) {
            this.postDataMap.putAll(JSONUtil.parse(postBody, Map.class));
        }
    }

    // Returns the trimmed query parameter, or fails with HTTP 400 and the error message when it is missing or blank.
    public String getQueryParameter(String key, String errorMessage) throws QueryParameterNotFoundException {
        String value = this.getOptionalQueryParameter(key);
        if (StringUtil.isEmpty(value)) {
            throw new QueryParameterNotFoundException(errorMessage);
        }
        return value;
    }

    public String getOptionalQueryParameter(String key) {
        Deque<String> values = this.qps.get(key);
        return values == null ? null : values.getFirst().trim();
    }

    // Returns the trimmed string value from the post body, or fails with HTTP 400 and the error message when it is missing or blank.
    public String getPostData(String key, String errorMessage) throws BackendException {
        String value = this.getOptionalPostData(key);
        if (value == null) {
            throw new ControlledException(errorMessage);
        }
        return value;
    }

    // Returns the trimmed string value for the key, or null when it is missing or blank.
    public String getOptionalPostData(String key) throws BackendException {
        try {
            String value = (String) this.postDataMap.get(key);
            return StringUtil.isEmpty(value) ? null : value.trim();
        } catch (ClassCastException exception) {
            throw new ControlledException("The value of \"" + key + "\" must be a string.");
        }
    }

}
