package internal.sdmxdl.cli;

import static sdmxdl.format.csv.CsvPersistence.IGNORE_HEADER_PROPERTY;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import nbbrd.console.picocli.text.TextOutput;
import org.jspecify.annotations.Nullable;
import picocli.CommandLine;
import sdmxdl.DataSet;
import sdmxdl.MetaSet;
import sdmxdl.SdmxManager;
import sdmxdl.ext.FileFormat;

/**
 * Options of the commands that write data in an export format instead of their default table.
 */
@lombok.Getter
@lombok.Setter
public class ExportFormatOptions {

    @CommandLine.Option(
            names = {"--format"},
            paramLabel = "<format>",
            descriptionKey = "cli.export.format")
    private @Nullable String format;

    @CommandLine.Option(
            names = {"-P", "--property"},
            paramLabel = "<name=value>",
            descriptionKey = "cli.export.property")
    private @Nullable Map<String, String> properties;

    public boolean isExporting() {
        return format != null;
    }

    public void export(TextOutput output, SdmxManager<?> manager, MetaSet meta, DataSet data) throws IOException {
        FileFormat<DataSet> fileFormat =
                manager.getExportPersistence(format).getDataSetFormat(meta, getProperties(output));
        if (output.hasFile()) {
            try (OutputStream stream = newFileStream(output)) {
                fileFormat.formatStream(data, stream);
            }
        } else {
            OutputStream stream = output.getStdOutStream();
            fileFormat.formatStream(data, stream);
            stream.flush();
        }
    }

    private Map<String, String> getProperties(TextOutput output) throws IOException {
        Map<String, String> result = properties != null ? new HashMap<>(properties) : new HashMap<>();
        if (output.isAppending()) {
            result.putIfAbsent(IGNORE_HEADER_PROPERTY.getKey(), Boolean.toString(true));
        }
        return result;
    }

    private static OutputStream newFileStream(TextOutput output) throws IOException {
        OutputStream result = output.isAppend()
                ? Files.newOutputStream(output.getFile(), StandardOpenOption.CREATE, StandardOpenOption.APPEND)
                : Files.newOutputStream(output.getFile());
        return output.isGzippedFile() ? new GZIPOutputStream(result) : result;
    }
}
