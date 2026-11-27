package internal.sdmxdl.script;

import java.util.List;
import lombok.NonNull;

/**
 * Language-agnostic description of a CLI call producing CSV.
 */
@lombok.Value
@lombok.Builder
public class CliCall {

    @lombok.Singular
    @NonNull List<String> arguments;

    @lombok.Singular
    @NonNull List<String> warnings;
}
