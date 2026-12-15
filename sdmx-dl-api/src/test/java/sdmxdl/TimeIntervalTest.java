package sdmxdl;

import static org.assertj.core.api.Assertions.*;
import static sdmxdl.Duration.*;
import static sdmxdl.TimeInterval.parse;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import nbbrd.design.MightBePromoted;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

public class TimeIntervalTest {

    @SuppressWarnings("DataFlowIssue")
    @Test
    public void testFactories() {
        assertThatNullPointerException().isThrownBy(() -> parse(null));

        assertThatExceptionOfType(DateTimeParseException.class).isThrownBy(() -> parse("2010-02-15T00:00\\P2D"));

        assertThatExceptionOfType(DateTimeParseException.class).isThrownBy(() -> parse("2010-02-15T00:00"));

        assertThatExceptionOfType(DateTimeParseException.class).isThrownBy(() -> parse("P2D"));

        assertThatExceptionOfType(DateTimeParseException.class).isThrownBy(() -> parse(""));

        for (Duration d : new Duration[] {P1Y, P1M, P1D, PT1H, PT1M, PT1S}) {
            assertThat(parse("2010-02-15T11:22:33.444/" + d))
                    .returns(D2010_02_15T11_22_33_444, TimeInterval::getStart)
                    .returns(d, TimeInterval::getDuration);

            assertThat(parse("2010-02-15T11:22:33/" + d))
                    .returns(D2010_02_15T11_22_33, TimeInterval::getStart)
                    .returns(d, TimeInterval::getDuration);

            assertThat(parse("2010-02-15T11:22/" + d))
                    .returns(D2010_02_15T11_22, TimeInterval::getStart)
                    .returns(d, TimeInterval::getDuration);

            assertThat(parse("2010-02-15T11/" + d))
                    .returns(D2010_02_15T11_00, TimeInterval::getStart)
                    .returns(d, TimeInterval::getDuration);

            assertThat(parse("2010-02-15/" + d))
                    .returns(D2010_02_15T00_00, TimeInterval::getStart)
                    .returns(d, TimeInterval::getDuration);

            assertThat(parse("2010-02/" + d))
                    .returns(D2010_02_01T00_00, TimeInterval::getStart)
                    .returns(d, TimeInterval::getDuration);

            assertThat(parse("2010/" + d))
                    .returns(D2010_01_01T00_00, TimeInterval::getStart)
                    .returns(d, TimeInterval::getDuration);
        }
    }

    @Test
    public void testFormatStart() {
        for (String text : new String[] {
            "2020",
            "2020-02",
            "2020-02-15",
            "2020-02-15T11",
            "2020-02-15T11:22",
            "2020-02-15T11:22:33",
            "2020-02-15T11:22:33.400"
        }) {
            assertThat(TimeInterval.formatStart(TimeInterval.parseStart(text))).isEqualTo(text);
        }
        assertThat(TimeInterval.formatStart(TimeInterval.parseStart("2020-01-01")))
                .isEqualTo("2020");
    }

    @Test
    public void testParseEndAndFormatEnd() {
        assertThat(TimeInterval.parseEnd("2020")).isEqualTo("2020-12-31T23:59:59.999999999");
        assertThat(TimeInterval.parseEnd("2020-02")).isEqualTo("2020-02-29T23:59:59.999999999");
        assertThat(TimeInterval.parseEnd("2020-02-15")).isEqualTo("2020-02-15T23:59:59.999999999");
        assertThat(TimeInterval.parseEnd("2020-02-15T11")).isEqualTo("2020-02-15T11:59:59.999999999");
        assertThat(TimeInterval.parseEnd("2020-02-15T11:22")).isEqualTo("2020-02-15T11:22:59.999999999");
        assertThat(TimeInterval.parseEnd("2020-02-15T11:22:33")).isEqualTo("2020-02-15T11:22:33.999999999");
        assertThat(TimeInterval.parseEnd("2020-02-15T11:22:33.4")).isEqualTo("2020-02-15T11:22:33.400");
        assertThatExceptionOfType(DateTimeParseException.class).isThrownBy(() -> TimeInterval.parseEnd("foo"));

        for (String text : new String[] {
            "2020",
            "2020-02",
            "2020-02-01",
            "2020-02-15",
            "2020-02-15T00",
            "2020-02-15T11:22",
            "2020-02-15T11:22:33",
            "2020-02-15T11:22:33.400"
        }) {
            assertThat(TimeInterval.formatEnd(TimeInterval.parseEnd(text))).isEqualTo(text);
        }
        assertThat(TimeInterval.formatEnd(TimeInterval.parseEnd("2020-12"))).isEqualTo("2020");
        assertThat(TimeInterval.formatEnd(D2010_01_01T00_00)).isEqualTo("2010-01-01T00:00:00.0");
        assertThat(TimeInterval.parseEnd(TimeInterval.formatEnd(D2010_01_01T00_00)))
                .isEqualTo(D2010_01_01T00_00);
    }

    @ParameterizedTest
    @CsvFileSource(resources = "StartDurationExamples.csv", useHeadersInDisplayName = true)
    public void testRepresentableAsString(String input, String output, String reduced) {
        if (output.equals("!")) {
            assertThatExceptionOfType(DateTimeParseException.class).isThrownBy(() -> parse(input));
        } else {
            assertThat(parse(input)).hasToString(output).returns(reduced, TimeInterval::toShortString);
        }
    }

    private static final LocalDateTime D2010_02_15T11_22_33_444 = LocalDateTime.parse("2010-02-15T11:22:33.444");
    private static final LocalDateTime D2010_02_15T11_22_33 = LocalDateTime.parse("2010-02-15T11:22:33");
    private static final LocalDateTime D2010_02_15T11_22 = LocalDateTime.parse("2010-02-15T11:22");
    private static final LocalDateTime D2010_02_15T11_00 = LocalDateTime.parse("2010-02-15T11:00");
    private static final LocalDateTime D2010_02_15T00_00 = LocalDateTime.parse("2010-02-15T00:00");
    private static final LocalDateTime D2010_02_01T00_00 = LocalDateTime.parse("2010-02-01T00:00");
    private static final LocalDateTime D2010_01_01T00_00 = LocalDateTime.parse("2010-01-01T00:00");

    @MightBePromoted
    private static final Duration PT1H = Duration.parse("PT1H");

    @MightBePromoted
    private static final Duration PT1M = Duration.parse("PT1M");

    @MightBePromoted
    private static final Duration PT1S = Duration.parse("PT1S");
}
