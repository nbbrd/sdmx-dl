package sdmxdl.provider.ri.readers;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.service.ServiceProvider;
import sdmxdl.*;
import sdmxdl.file.FileSource;
import sdmxdl.file.spi.FileContext;
import sdmxdl.file.spi.Reader;
import sdmxdl.format.ObsParser;
import sdmxdl.provider.file.CachedFileClient;
import sdmxdl.provider.file.FileClient;
import sdmxdl.provider.file.FileConnection;
import sdmxdl.provider.file.LazyFileClient;

@DirectImpl
@ServiceProvider
public final class XmlReader implements Reader {

    @Override
    public @NonNull String getReaderId() {
        return "XML";
    }

    @Override
    public int getReaderRank() {
        return UNKNOWN_READER_RANK;
    }

    @Override
    public boolean isReaderAvailable() {
        return true;
    }

    @Override
    public boolean canRead(@NonNull FileSource source) {
        return isXmlFileName(source.getData());
    }

    @Override
    public @NonNull Connection read(
            @NonNull FileSource source, @NonNull Languages languages, @NonNull FileContext context)
            throws IOException, IllegalArgumentException {
        if (!canRead(source)) {
            throw new IllegalArgumentException(source.toString());
        }
        return new FileConnection(getClient(source, context), getDataflow(source), languages);
    }

    private boolean isXmlFileName(File file) {
        return file.toString().toLowerCase(Locale.ROOT).endsWith(".xml");
    }

    private FileClient getClient(FileSource source, FileContext context) throws IOException {
        EventListener eventListener = context.getEventListener(source);
        FileClient client = new LazyFileClient(
                () -> new XmlFileClient(source, new XmlDecoder(eventListener), ObsParser::newDefault, eventListener));
        return CachedFileClient.of(client, context.getReaderCache(source), source);
    }

    private static final StructureRef EMPTY = StructureRef.of("", "", "");

    private Flow getDataflow(FileSource source) {
        return Flow.builder()
                .ref(source.asDataflowRef())
                .structureRef(EMPTY)
                .name(FileSource.asFlowLabel(source))
                .build();
    }
}
