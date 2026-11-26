package bertil.agent.utils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public abstract class DateUtil {

    private static final DateTimeFormatter YYYYMMDDHHMMSS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter ISO8601_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    public static LocalDateTime nowUTC() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    public static String toYYYYMMDDHHMMSS(LocalDateTime dateTime) {
        return dateTime.format(YYYYMMDDHHMMSS);
    }

    // Formats a UTC date time as ISO 8601 with a "Z" suffix, for example "2026-11-16T11:54:27Z", which JavaScript's Date can parse.
    public static String toISO8601UTC(LocalDateTime dateTimeUTC) {
        return dateTimeUTC.format(ISO8601_UTC);
    }

}
