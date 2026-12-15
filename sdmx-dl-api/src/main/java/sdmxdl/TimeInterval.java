package sdmxdl;

import static java.time.temporal.ChronoField.NANO_OF_SECOND;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import lombok.NonNull;
import nbbrd.design.MightBePromoted;
import nbbrd.design.RepresentableAsString;
import nbbrd.design.StaticFactoryMethod;
import org.jspecify.annotations.Nullable;

/**
 * Simplified implementation of <a
 * href="https://en.wikipedia.org/wiki/ISO_8601#Time_intervals">ISO-8601 time intervals</a> that
 * uses the <code>start/duration</code> expression such as <code>2007-03-01T13:00:00Z/P1Y2M10DT2H30M
 * </code>.
 */
@RepresentableAsString
@lombok.Value(staticConstructor = "of")
public class TimeInterval implements HasShortString {

    @StaticFactoryMethod
    public static @NonNull TimeInterval parse(@NonNull CharSequence text) throws DateTimeParseException {
        String textAsString = text.toString();
        int index = textAsString.indexOf(SOLIDUS);
        if (index == -1) {
            throw new DateTimeParseException("Cannot parse time interval", text, 0);
        }
        return new TimeInterval(
                parseStart(textAsString.substring(0, index)), Duration.parse(textAsString.substring(index + 1)));
    }

    /**
     * Parses a reduced-precision <a
     * href="https://en.wikipedia.org/wiki/ISO_8601#Reduced_precision">ISO-8601</a> date-time such
     * as {@code 2020}, {@code 2020-01}, {@code 2020-01-01} or {@code 2020-01-01T13:00:00} into a
     * {@link LocalDateTime} by defaulting missing lower-order fields to their minimum value.
     *
     * <p>This is intended for parsing open-ended query period bounds (e.g. {@code
     * startPeriod}/{@code endPeriod}).
     *
     * @param text the text to parse; must not be null
     * @return a non-null local date-time
     * @throws DateTimeParseException if the text cannot be parsed
     */
    public static @NonNull LocalDateTime parseStart(@NonNull CharSequence text) throws DateTimeParseException {
        return LocalDateTime.parse(text, AT_LEAST_YEAR);
    }

    /**
     * Formats a period lower bound with the shortest reduced-precision ISO-8601 text that {@link
     * #parseStart(CharSequence)} maps back to the same value, such as {@code 2020} for {@code
     * 2020-01-01T00:00}.
     *
     * @param start the bound to format; must not be null
     * @return a non-null text
     */
    public static @NonNull String formatStart(@NonNull LocalDateTime start) {
        return getAsShortString(start, ChronoUnit.YEARS);
    }

    /**
     * Parses a reduced-precision <a
     * href="https://en.wikipedia.org/wiki/ISO_8601#Reduced_precision">ISO-8601</a> date-time into
     * the last instant of the period it denotes, such as {@code 2020-12-31T23:59:59.999999999} for
     * {@code 2020} or {@code 2020-06-30T23:59:59.999999999} for {@code 2020-06}. A date-time with a
     * fraction of second is parsed as is.
     *
     * <p>This is intended for parsing inclusive query period upper bounds (e.g. {@code endPeriod}),
     * following the SDMX semantics where {@code endPeriod=2020} includes the whole year.
     *
     * @param text the text to parse; must not be null
     * @return a non-null local date-time
     * @throws DateTimeParseException if the text cannot be parsed
     * @see #formatEnd(LocalDateTime)
     */
    public static @NonNull LocalDateTime parseEnd(@NonNull CharSequence text) throws DateTimeParseException {
        LocalDateTime start = parseStart(text);
        ChronoUnit precision = getPrecisionOrNull(text.length());
        return precision != null ? start.plus(1, precision).minusNanos(1) : start;
    }

    /**
     * Formats an inclusive period upper bound with the shortest reduced-precision ISO-8601 text that
     * {@link #parseEnd(CharSequence)} maps back to the same value, such as {@code 2020} for {@code
     * 2020-12-31T23:59:59.999999999}. A bound that is not the end of a period keeps a fraction of
     * second, such as {@code 2020-01-01T00:00:00.0}.
     *
     * @param end the bound to format; must not be null
     * @return a non-null text
     */
    public static @NonNull String formatEnd(@NonNull LocalDateTime end) {
        LocalDateTime next = end.plusNanos(1);
        if (next.getNano() != 0) {
            // not the end of a period: keep a fraction of second so that it is parsed as is
            return end.getNano() == 0 ? toIsoString(end) + ".0" : end.toString();
        }
        ChronoUnit precision = getMinChronoUnit(
                next.getSecond(), next.getMinute(), next.getHour(), next.getDayOfMonth(), next.getMonthValue());
        return getAsShortString(next.minus(1, precision), precision);
    }

    private static @Nullable ChronoUnit getPrecisionOrNull(int length) {
        switch (length) {
            case 4:
                return ChronoUnit.YEARS;
            case 7:
                return ChronoUnit.MONTHS;
            case 10:
                return ChronoUnit.DAYS;
            case 13:
                return ChronoUnit.HOURS;
            case 16:
                return ChronoUnit.MINUTES;
            case 19:
                return ChronoUnit.SECONDS;
            default:
                return null;
        }
    }

    @NonNull LocalDateTime start;

    @NonNull Duration duration;

    @Override
    public String toString() {
        return toIsoString(start) + SOLIDUS + duration;
    }

    @Override
    public @NonNull String toShortString() {
        return getStartAsShortString() + SOLIDUS + duration;
    }

    /**
     * Gets the start part of this time interval as a short string using the <a
     * href="https://en.wikipedia.org/wiki/ISO_8601#Reduced_precision">ISO_8601 reduced
     * precision</a> mechanism.
     *
     * @return a non-null string
     */
    public @NonNull String getStartAsShortString() {
        return getAsShortString(start, duration.getMinChronoUnit());
    }

    private static String getAsShortString(LocalDateTime temporal, ChronoUnit precision) {
        if (temporal.getNano() != 0) {
            return temporal.toString();
        }

        int year = temporal.getYear();
        int month = temporal.getMonthValue();
        int day = temporal.getDayOfMonth();
        int hour = temporal.getHour();
        int minute = temporal.getMinute();
        int second = temporal.getSecond();

        ChronoUnit startUnit = getMinChronoUnit(second, minute, hour, day, month);
        ChronoUnit min = min(startUnit, precision);

        switch (min) {
            case SECONDS:
                return year
                        + (month < 10 ? "-0" : "-")
                        + month
                        + (day < 10 ? "-0" : "-")
                        + day
                        + (hour < 10 ? "T0" : "T")
                        + hour
                        + (minute < 10 ? ":0" : ":")
                        + minute
                        + (second < 10 ? ":0" : ":")
                        + second;
            case MINUTES:
                return year
                        + (month < 10 ? "-0" : "-")
                        + month
                        + (day < 10 ? "-0" : "-")
                        + day
                        + (hour < 10 ? "T0" : "T")
                        + hour
                        + (minute < 10 ? ":0" : ":")
                        + minute;
            case HOURS:
                return year
                        + (month < 10 ? "-0" : "-")
                        + month
                        + (day < 10 ? "-0" : "-")
                        + day
                        + (hour < 10 ? "T0" : "T")
                        + hour;
            case DAYS:
                return year + (month < 10 ? "-0" : "-") + month + (day < 10 ? "-0" : "-") + day;
            case MONTHS:
                return year + (month < 10 ? "-0" : "-") + month;
            case YEARS:
                return String.valueOf(year);
            default:
                return toIsoString(temporal);
        }
    }

    @MightBePromoted
    private static <T extends Comparable<T>> T min(T first, T second) {
        return first.compareTo(second) < 0 ? first : second;
    }

    private static ChronoUnit getMinChronoUnit(int second, int minute, int hour, int day, int month) {
        if (second != 0) return ChronoUnit.SECONDS;
        if (minute != 0) return ChronoUnit.MINUTES;
        if (hour != 0) return ChronoUnit.HOURS;
        if (day != 1) return ChronoUnit.DAYS;
        if (month != 1) return ChronoUnit.MONTHS;
        return ChronoUnit.YEARS;
    }

    private static final DateTimeFormatter AT_LEAST_YEAR = new DateTimeFormatterBuilder()
            .appendValue(ChronoField.YEAR, 4)
            .optionalStart()
            .appendLiteral('-')
            .appendPattern("MM")
            .optionalStart()
            .appendLiteral('-')
            .appendPattern("dd")
            .optionalStart()
            .appendLiteral('T')
            .appendPattern("HH")
            .optionalStart()
            .appendLiteral(':')
            .appendPattern("mm")
            .optionalStart()
            .appendLiteral(':')
            .appendPattern("ss")
            .optionalStart()
            .appendFraction(NANO_OF_SECOND, 0, 9, true)
            .optionalEnd()
            .optionalEnd()
            .optionalEnd()
            .optionalEnd()
            .optionalEnd()
            .optionalEnd()
            .parseDefaulting(ChronoField.MONTH_OF_YEAR, 1)
            .parseDefaulting(ChronoField.DAY_OF_MONTH, 1)
            .parseDefaulting(ChronoField.HOUR_OF_DAY, 0)
            .parseDefaulting(ChronoField.MINUTE_OF_HOUR, 0)
            .parseDefaulting(ChronoField.SECOND_OF_MINUTE, 0)
            .parseDefaulting(ChronoField.NANO_OF_SECOND, 0)
            .toFormatter(Locale.ROOT);

    private static final char SOLIDUS = '/';

    private static String toIsoString(LocalDateTime start) {
        String result = start.toString();
        return result.length() == 16 ? (result + ":00") : result;
    }
}
