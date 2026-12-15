package sdmxdl.format.xml;

import lombok.experimental.Delegate;
import nbbrd.design.DirectImpl;
import nbbrd.service.ServiceProvider;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.PersistenceSupport;

@DirectImpl
@ServiceProvider
public final class XmlPersistence implements Persistence {

    @Delegate
    private final PersistenceSupport persistence = PersistenceSupport.builder()
            .id("XML")
            .rank(100)
            .webSourcesFormatInfo(FileFormatInfo.of(XmlWebSourcesFormat.INSTANCE))
            .webSourcesFactory(ignore -> XmlWebSourcesFormat.INSTANCE)
            .build();
}
