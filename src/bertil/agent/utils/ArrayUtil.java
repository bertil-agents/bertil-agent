package bertil.agent.utils;

// Our facade for array helpers.
public abstract class ArrayUtil {

    // Whether the haystack contains at least one of the needles.
    @SafeVarargs
    public static <T> boolean containsAny(T[] haystack, T... needles) {

        for (T needleT : needles) {

            for (T haystackT : haystack) {
                if (haystackT.equals(needleT)) {
                    return true;
                }
            }

        }

        return false;

    }

}
