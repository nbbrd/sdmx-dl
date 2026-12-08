package sdmxdl.format.protobuf;

import static java.nio.charset.StandardCharsets.UTF_8;
import static nbbrd.io.text.TextFormatter.onFormattingWriter;
import static nbbrd.io.text.TextParser.onParsingReader;

import com.google.protobuf.util.JsonFormat;
import java.io.IOException;
import java.io.Reader;
import java.util.Collections;
import java.util.Map;
import nbbrd.design.DirectImpl;
import nbbrd.service.ServiceProvider;
import sdmxdl.DataRepository;
import sdmxdl.DataSet;
import sdmxdl.HasPersistence;
import sdmxdl.MetaSet;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.FileFormatSupport;
import sdmxdl.format.PersistenceSupport;
import sdmxdl.format.protobuf.web.WebSourcesDto;
import sdmxdl.web.MonitorReports;
import sdmxdl.web.WebSources;

@DirectImpl
@ServiceProvider
public final class JsonPersistence implements Persistence {

    private final JsonFormat.Parser parser = JsonFormat.parser();

    private final JsonFormat.Printer formatter = JsonFormat.printer();

    @lombok.experimental.Delegate
    private final PersistenceSupport persistence = PersistenceSupport.builder()
            .id("JSON")
            .rank(200)
            .formatInfo(DataRepository.class, FileFormatInfo.of(create(DataRepository.class, Collections.emptyMap())))
            .formatInfo(MonitorReports.class, FileFormatInfo.of(create(MonitorReports.class, Collections.emptyMap())))
            .formatInfo(WebSources.class, FileFormatInfo.of(create(WebSources.class, Collections.emptyMap())))
            .factory(this::create)
            .dataFactory(this::createData)
            .formatInfo(
                    DataSet.class,
                    FileFormatInfo.builder()
                            .mediaType("application/json")
                            .fileExtension(".json")
                            .parsingSupported(true)
                            .formattingSupported(true)
                            .description("Series with their attributes and observations, for scripts and web apps")
                            .build())
            .build();

    @SuppressWarnings("unchecked")
    private <T extends HasPersistence> FileFormat<T> create(Class<T> type, Map<String, String> properties) {
        if (DataRepository.class.equals(type)) {
            return (FileFormat<T>) FileFormatSupport.builder(DataRepository.class)
                    .parser(onParsingReader(this::parseJsonRepository)
                            .andThen(ProtoApi::toDataRepository)
                            .asFileParser(UTF_8))
                    .formatter(onFormattingWriter(formatter::appendTo)
                            .compose(ProtoApi::fromDataRepository)
                            .asFileFormatter(UTF_8))
                    .mediaType("application/json")
                    .extension(".json")
                    .build();
        }
        if (MonitorReports.class.equals(type)) {
            return (FileFormat<T>) FileFormatSupport.builder(MonitorReports.class)
                    .parser(onParsingReader(this::parseJsonReports)
                            .andThen(ProtoWeb::toMonitorReports)
                            .asFileParser(UTF_8))
                    .formatter(onFormattingWriter(formatter::appendTo)
                            .compose(ProtoWeb::fromMonitorReports)
                            .asFileFormatter(UTF_8))
                    .mediaType("application/json")
                    .extension(".json")
                    .build();
        }
        if (WebSources.class.equals(type)) {
            return (FileFormat<T>) FileFormatSupport.builder(WebSources.class)
                    .parser(onParsingReader(this::parseJsonSources)
                            .andThen(ProtoWeb::toWebSources)
                            .asFileParser(UTF_8))
                    .formatter(onFormattingWriter(formatter::appendTo)
                            .compose(ProtoWeb::fromWebSources)
                            .asFileFormatter(UTF_8))
                    .mediaType("application/json")
                    .extension(".json")
                    .build();
        }
        return FileFormat.noOp();
    }

    private FileFormat<DataSet> createData(MetaSet meta, Map<String, String> properties) {
        return FileFormatSupport.builder(DataSet.class)
                .parser(onParsingReader(this::parseJsonDataSet)
                        .andThen(ProtoApi::toDataSet)
                        .asFileParser(UTF_8))
                .formatter(onFormattingWriter(formatter::appendTo)
                        .compose(ProtoApi::fromDataSet)
                        .asFileFormatter(UTF_8))
                .mediaType("application/json")
                .extension(".json")
                .build();
    }

    private DataSetDto parseJsonDataSet(Reader reader) throws IOException {
        DataSetDto.Builder builder = DataSetDto.newBuilder();
        parser.merge(reader, builder);
        return builder.build();
    }

    private sdmxdl.format.protobuf.web.MonitorReportsDto parseJsonReports(Reader reader) throws IOException {
        sdmxdl.format.protobuf.web.MonitorReportsDto.Builder builder =
                sdmxdl.format.protobuf.web.MonitorReportsDto.newBuilder();
        parser.merge(reader, builder);
        return builder.build();
    }

    private DataRepositoryDto parseJsonRepository(Reader reader) throws IOException {
        DataRepositoryDto.Builder builder = DataRepositoryDto.newBuilder();
        parser.merge(reader, builder);
        return builder.build();
    }

    private WebSourcesDto parseJsonSources(Reader reader) throws IOException {
        WebSourcesDto.Builder builder = WebSourcesDto.newBuilder();
        parser.merge(reader, builder);
        return builder.build();
    }
}
