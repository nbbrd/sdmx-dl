package sdmxdl.format.protobuf;

import static nbbrd.io.FileFormatter.onFormattingStream;
import static nbbrd.io.FileParser.onParsingStream;

import com.google.protobuf.MessageLite;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collections;
import java.util.Map;
import nbbrd.design.DirectImpl;
import nbbrd.service.ServiceProvider;
import sdmxdl.DataRepository;
import sdmxdl.DataSet;
import sdmxdl.MetaSet;
import sdmxdl.ext.FileFormat;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.format.FileFormatSupport;
import sdmxdl.format.PersistenceSupport;
import sdmxdl.format.protobuf.web.MonitorReportsDto;
import sdmxdl.format.protobuf.web.WebSourcesDto;
import sdmxdl.web.MonitorReports;
import sdmxdl.web.WebSources;

@DirectImpl
@ServiceProvider
public final class ProtobufPersistence implements Persistence {

    @lombok.experimental.Delegate
    private final PersistenceSupport persistence = PersistenceSupport.builder()
            .id("PROTOBUF")
            .rank(300)
            .dataRepositoryFormatInfo(FileFormatInfo.of(createDataRepository(Collections.emptyMap())))
            .dataRepositoryFactory(ProtobufPersistence::createDataRepository)
            .monitorReportsFormatInfo(FileFormatInfo.of(createMonitorReports(Collections.emptyMap())))
            .monitorReportsFactory(ProtobufPersistence::createMonitorReports)
            .webSourcesFormatInfo(FileFormatInfo.of(createWebSources(Collections.emptyMap())))
            .webSourcesFactory(ProtobufPersistence::createWebSources)
            .dataSetFormatInfo(FileFormatInfo.builder()
                    .mediaType("application/x-protobuf")
                    .fileExtension(".protobuf")
                    .parsingSupported(true)
                    .formattingSupported(true)
                    .description("Compact binary, for programs using Protocol Buffers")
                    .build())
            .dataSetFactory(ProtobufPersistence::createDataSet)
            .build();

    private static FileFormat<DataRepository> createDataRepository(Map<String, String> properties) {
        return FileFormatSupport.builder(DataRepository.class)
                .parser(onParsingStream(DataRepositoryDto::parseFrom).andThen(ProtoApi::toDataRepository))
                .formatter(
                        onFormattingStream(ProtobufPersistence::writeProtobuf).compose(ProtoApi::fromDataRepository))
                .mediaType("application/x-protobuf")
                .extension(".protobuf")
                .build();
    }

    private static FileFormat<MonitorReports> createMonitorReports(Map<String, String> properties) {
        return FileFormatSupport.builder(MonitorReports.class)
                .parser(onParsingStream(MonitorReportsDto::parseFrom).andThen(ProtoWeb::toMonitorReports))
                .formatter(
                        onFormattingStream(ProtobufPersistence::writeProtobuf).compose(ProtoWeb::fromMonitorReports))
                .mediaType("application/x-protobuf")
                .extension(".protobuf")
                .build();
    }

    private static FileFormat<WebSources> createWebSources(Map<String, String> properties) {
        return FileFormatSupport.builder(WebSources.class)
                .parser(onParsingStream(WebSourcesDto::parseFrom).andThen(ProtoWeb::toWebSources))
                .formatter(
                        onFormattingStream(ProtobufPersistence::writeProtobuf).compose(ProtoWeb::fromWebSources))
                .mediaType("application/x-protobuf")
                .extension(".protobuf")
                .build();
    }

    private static FileFormat<DataSet> createDataSet(MetaSet meta, Map<String, String> properties) {
        return FileFormatSupport.builder(DataSet.class)
                .parser(onParsingStream(DataSetDto::parseFrom).andThen(ProtoApi::toDataSet))
                .formatter(
                        onFormattingStream(ProtobufPersistence::writeProtobuf).compose(ProtoApi::fromDataSet))
                .mediaType("application/x-protobuf")
                .extension(".protobuf")
                .build();
    }

    private static void writeProtobuf(MessageLite message, OutputStream outputStream) throws IOException {
        message.writeTo(outputStream);
    }
}
