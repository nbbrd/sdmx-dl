package sdmxdl.format.kryo;

import nbbrd.design.DirectImpl;
import nbbrd.service.ServiceProvider;
import sdmxdl.DataRepository;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.PersistenceSupport;
import sdmxdl.web.MonitorReports;
import sdmxdl.web.WebSources;

@DirectImpl
@ServiceProvider
public final class KryoPersistence implements Persistence {

    private static final FileFormat<DataRepository> DATA_REPOSITORY_FORMAT = KryoFileFormat.of(DataRepository.class);

    private static final FileFormat<MonitorReports> MONITOR_REPORTS_FORMAT = KryoFileFormat.of(MonitorReports.class);

    private static final FileFormat<WebSources> WEB_SOURCES_FORMAT = KryoFileFormat.of(WebSources.class);

    @lombok.experimental.Delegate
    private final PersistenceSupport persistence = PersistenceSupport.builder()
            .id("KRYO")
            .rank(400)
            .dataRepositoryFormatInfo(FileFormatInfo.of(DATA_REPOSITORY_FORMAT))
            .dataRepositoryFactory(ignore -> DATA_REPOSITORY_FORMAT)
            .monitorReportsFormatInfo(FileFormatInfo.of(MONITOR_REPORTS_FORMAT))
            .monitorReportsFactory(ignore -> MONITOR_REPORTS_FORMAT)
            .webSourcesFormatInfo(FileFormatInfo.of(WEB_SOURCES_FORMAT))
            .webSourcesFactory(ignore -> WEB_SOURCES_FORMAT)
            .build();
}
