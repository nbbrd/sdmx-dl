package sdmxdl.cli;

import internal.sdmxdl.cli.WebOptions;
import internal.sdmxdl.cli.ext.CsvTable;
import internal.sdmxdl.cli.ext.RFC4180OutputOptions;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import sdmxdl.SdmxManager;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.csv.CsvUtil;

@CommandLine.Command(name = "formats")
public final class ListFormatsCommand implements Callable<Void> {

    @CommandLine.Mixin
    private WebOptions web;

    @CommandLine.Mixin
    private final RFC4180OutputOptions csv = new RFC4180OutputOptions();

    @Override
    public Void call() throws Exception {
        getTable().write(csv, getRows());
        return null;
    }

    private static CsvTable<Persistence> getTable() {
        return CsvTable.builderOf(Persistence.class)
                .columnOf("Format", SdmxManager::getExportFormatId)
                .columnOf("MediaType", persistence -> getInfo(persistence).getMediaType())
                .columnOf("Extension", persistence -> getInfo(persistence).getFileExtension())
                .columnOf("Properties", Persistence::getPersistencePropertyNames, CsvUtil.DEFAULT_LIST_FORMATTER)
                .columnOf("Description", persistence -> getInfo(persistence).getDescription())
                .build();
    }

    private List<Persistence> getRows() throws IOException {
        return web.loadManager().getExportPersistences();
    }

    private static FileFormatInfo getInfo(Persistence persistence) {
        return Objects.requireNonNull(SdmxManager.getExportInfoOrNull(persistence));
    }
}
