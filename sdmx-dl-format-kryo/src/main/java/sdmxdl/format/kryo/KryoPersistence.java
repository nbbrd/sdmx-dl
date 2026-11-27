package sdmxdl.format.kryo;

import java.util.Map;
import nbbrd.design.DirectImpl;
import nbbrd.service.ServiceProvider;
import sdmxdl.DataSet;
import sdmxdl.HasPersistence;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.PersistenceSupport;

@DirectImpl
@ServiceProvider
public final class KryoPersistence implements Persistence {

    @lombok.experimental.Delegate
    private final PersistenceSupport persistence = PersistenceSupport.builder()
            .id("KRYO")
            .rank(400)
            .formatInfo(sdmxdl.DataRepository.class, FileFormatInfo.of(KryoFileFormat.of(sdmxdl.DataRepository.class)))
            .formatInfo(
                    sdmxdl.web.MonitorReports.class,
                    FileFormatInfo.of(KryoFileFormat.of(sdmxdl.web.MonitorReports.class)))
            .formatInfo(sdmxdl.web.WebSources.class, FileFormatInfo.of(KryoFileFormat.of(sdmxdl.web.WebSources.class)))
            .factory(KryoPersistence::create)
            .build();

    private static <T extends HasPersistence> FileFormat<T> create(Class<T> type, Map<String, String> properties) {
        return DataSet.class.equals(type) ? FileFormat.noOp() : KryoFileFormat.of(type);
    }
}
