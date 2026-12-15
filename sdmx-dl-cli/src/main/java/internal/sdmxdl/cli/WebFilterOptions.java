package internal.sdmxdl.cli;

import picocli.CommandLine;

/**
 * Optional observation-level filtering options for data queries.
 *
 * @author Philippe Charles
 */
@lombok.Getter
@lombok.Setter
public class WebFilterOptions {

    @CommandLine.Option(
            names = {"--start"},
            paramLabel = "<period>",
            description = "Start period (inclusive), e.g. 2020, 2020-01 or 2020-01-01.")
    private String startPeriod;

    @CommandLine.Option(
            names = {"--end"},
            paramLabel = "<period>",
            description = "End period (inclusive, up to the end of the period), e.g. 2020, 2020-12 or 2020-12-31.")
    private String endPeriod;

    @CommandLine.Option(
            names = {"--first-n"},
            paramLabel = "<count>",
            description = "Keep only the first N observations of each series (0: no limit).")
    private Integer firstNObservations;

    @CommandLine.Option(
            names = {"--last-n"},
            paramLabel = "<count>",
            description = "Keep only the last N observations of each series (0: no limit).")
    private Integer lastNObservations;
}
