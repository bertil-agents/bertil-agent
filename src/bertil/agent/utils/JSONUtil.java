package bertil.agent.utils;

import bertil.agent.exceptions.BackendException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

// Our facade around Gson.
public abstract class JSONUtil {

    public static String toString(Object object) {
        return new Gson().toJson(object);
    }

    public static <T> T parse(String json, Class<T> c) throws BackendException {
        return parse(new Gson(), json, c);
    }

    // Parses JSON with snake_case keys (for example "session_id") into camelCase fields (for example "sessionID").
    public static <T> T parseSnakeCase(String json, Class<T> c) throws BackendException {
        Gson gson = new GsonBuilder().setFieldNamingStrategy(field -> toSnakeCase(field.getName())).create();
        return parse(gson, json, c);
    }

    // Converts a camelCase name to snake_case, keeping an all-capital abbreviation as one word ("totalCostUSD" -> "total_cost_usd").
    private static String toSnakeCase(String name) {
        return name
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1_$2")
                .toLowerCase();
    }

    private static <T> T parse(Gson gson, String json, Class<T> c) throws BackendException {
        try {
            return gson.fromJson(json, c);
        } catch (Exception e) {
            throw new BackendException(e);
        }
    }

}
