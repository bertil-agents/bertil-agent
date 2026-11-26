package bertil.agent.utils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.Checksum;

// Our facade for string helpers; it keeps general-purpose methods even when nothing calls them yet.
abstract public class StringUtil {

    // The index just after the first match of any of the patterns, or -1 when none is found.
    public static int getFirstIndexIncludePatternOf(String text, String... patterns) {
        int index = -1;
        String foundPattern = null;

        for (String pattern : patterns) {

            int i = text.indexOf(pattern);

            if (i == -1) {
                continue;
            }

            if (index == -1) {
                index = i;
            } else {
                index = Math.min(index, i);
            }

            foundPattern = pattern;

        }

        // append the pattern length
        if (foundPattern != null) {
            index += foundPattern.length();
        }

        return index;
    }

    // Removes accents and other diacritics, keeping the case ("Åsa Müller" -> "Asa Muller"); letters that don't decompose (ø, ð) are mapped by hand.
    private static String replaceAccents(String s) {
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replace("Ø", "O");
        s = s.replace("ø", "o");
        s = s.replace("Ð", "D");
        s = s.replace("ð", "d");
        return s;
    }

    // Whether the string is null or only whitespace. The literal text "null" throws, since it almost always means a null was turned into a string somewhere.
    public static boolean isEmpty(String s) {
        if (s != null && s.equals("null")) {
            throw new RuntimeException("Something went seriously wrong. The string is literally \"null\".");
        }
        return s == null || s.trim().length() == 0;
    }

    // Turns text into a lowercase, dash-separated URL slug without accents ("Åsa's Blog!" -> "asas-blog").
    public static String urlEncode(String url) {
        url = url.toLowerCase();

        url = replaceAccents(url);
        url = url.replace("'", "");

        url = url.replaceAll("\\W+", "-");
        url = url.replace("_", "-");

        // Replace duplicated dashes
        url = url.replaceAll("-+", "-");

        url = url.endsWith("-") ? url.substring(0, url.length() - 1) : url;
        url = url.startsWith("-") ? url.substring(1) : url;

        url = url.toLowerCase();

        url = URLEncoder.encode(url, StandardCharsets.UTF_8);

        return url;
    }

    public static String capitalize(String s) {
        return s.substring(0, 1).toUpperCase() + s.substring(1).toLowerCase();
    }

    public static String capitalizeJoin(String... items) {
        String s = "";
        for (String item : items) {
            s += capitalize(item);
        }
        return s;
    }

    public static String truncateKeepWords(String s, int maxLength, boolean appendTrailingDots) {

        if (s.length() <= maxLength) {
            return s;
        }

        String truncated = truncate(s, maxLength, false);

        int lastIndexSpace = truncated.lastIndexOf(" ");

        s = truncate(s, lastIndexSpace, appendTrailingDots);

        return s;
    }

    public static String truncate(String s, int maxLength) {
        return truncate(s, maxLength, false);
    }

    public static String truncate(String s, int maxLength, boolean appendTrailingDots) {
        maxLength = appendTrailingDots ? maxLength - 3 : maxLength;
        if (s.length() > maxLength) {
            String newString = s.substring(0, maxLength).trim();
            if (appendTrailingDots) {
                newString += "...";
            }
            return newString;
        }
        return s;
    }

    public static boolean isURL(String url) {
        return url.startsWith("http://") || url.startsWith("https://");
    }

    public static boolean sanitizedContains(String s1, String s2) {
        s1 = sanitizeStringForComparison(s1);
        s2 = sanitizeStringForComparison(s2);
        return s1.contains(s2);
    }

    public static boolean sanitizedEquals(String s1, String s2) {
        s1 = sanitizeStringForComparison(s1);
        s2 = sanitizeStringForComparison(s2);
        return s1.equals(s2);
    }

    // Normalizes text for loose comparison: lowercase, no accents, dashes for non-word characters and digits as roman numerals.
    private static String sanitizeStringForComparison(String s) {
        s = s.toLowerCase();
        s = replaceAccents(s);
        s = s.replaceAll("\\W+", "-");
        s = s.replace("1", "i");
        s = s.replace("2", "ii");
        s = s.replace("3", "iii");
        s = s.replace("4", "iv");
        s = s.replace("5", "v");
        s = s.replace("6", "vi");
        s = s.replace("7", "vii");
        s = s.replace("8", "viii");
        s = s.replace("9", "ix");
        return s;
    }

    public static boolean isEmail(String email) {
        return email.contains("@") && email.contains(".");
    }

    public static String getRandomAlphaNumericString(int size) {
        String charset = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
        String string = "";
        for (int i = 0; i < size; i++) {
            int index = new Random().nextInt(charset.length());
            string += charset.charAt(index);
        }
        return string;
    }

    public static String getRandomNumericString(int size) {
        String charset = "0123456789";
        String string = "";
        for (int i = 0; i < size; i++) {
            int index = new Random().nextInt(charset.length());
            string += charset.charAt(index);
        }
        return string;
    }

    public static String removeNewLines(String text) {
        return replaceNewLines(text, "");
    }

    public static String replaceNewLines(String s, String replaceWith) {
        s = s.replace("\n", replaceWith);
        s = s.replace("\r", replaceWith);
        return s;
    }

    public static String getNotEmpty(String... strings) {
        for (String s : strings) {
            if (!StringUtil.isEmpty(s)) {
                return s;
            }
        }
        return null;
    }

    public static String stripHTML(String s) {
        return s.replaceAll("\\<.*?\\>", "");
    }

    public static String getRandomString(String... args) {
        int rnd = new Random().nextInt(args.length);
        return args[rnd];
    }

    public static int getLastIndexOf(String text, String... patterns) {
        int index = -1;

        for (String pattern : patterns) {

            int i = text.lastIndexOf(pattern);

            if (i == -1) {
                continue;
            }

            index = Math.max(index, i);

        }

        return index;
    }

    public static boolean isInt(String s) {
        try {
            Integer.parseInt(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static boolean contains(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    public static List<String> split(String s, int i) {
        List<String> strings = new ArrayList<>();

        while (true) {

            if (s.length() <= i) {
                strings.add(s);
                break;
            } else {
                strings.add(s.substring(0, i));
                s = s.substring(i);
            }

        }

        return strings;
    }

    public static long getChecksum(String id) {
        Checksum crc32 = new CRC32();
        crc32.update(id.getBytes());

        int checksum = (int) crc32.getValue();

        if (checksum < 0) {
            checksum = -1 * checksum;
        }

        return checksum;
    }

    public static String coalesce(String s, String defaultValue) {
        return s == null ? defaultValue : s;
    }

    public static String coalesceEmpty(String s, String defaultValue) {
        return StringUtil.isEmpty(s) ? defaultValue : s;
    }

    public static String toPretty(int i) {
        DecimalFormat df = new DecimalFormat("###,###,###,###");
        return df.format(i);
    }

    // Escapes backslashes and double quotes, so the text can be placed inside a JSON string.
    public static String escapeJSONValue(String s) {
        s = s.replace("\\", "\\\\");
        s = s.replace("\"", "\\\"");
        return s;
    }

    public static String padRight(String s, int maxLength) {
        int lengthRemaining = maxLength - s.length();
        return s + " ".repeat(lengthRemaining);
    }

    public static String padLeft(String s, int maxLength) {
        int lengthRemaining = maxLength - s.length();
        return " ".repeat(lengthRemaining) + s;
    }

    public static String round2Decimals(double d) {
        return String.format("%.2f", d);
    }

}
