package sdmxdl.grpc.v2;

import com.google.protobuf.ByteString;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import sdmxdl.DataRequest;
import sdmxdl.SdmxManager;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.web.SdmxWebManager;

/**
 * Data export based on the data formats of the persistences, shared by gRPC and REST.
 */
@lombok.experimental.UtilityClass
class ProtoExport {

    static final String DEFAULT_FORMAT = "csv";

    /** Takes export persistences, see {@link SdmxManager#getExportPersistences()}. */
    static ListExportFormatsResponseDto toExportFormatsResponse(List<Persistence> persistences) {
        List<ExportFormatDto> items =
                persistences.stream().map(ProtoExport::fromPersistence).toList();
        return ListExportFormatsResponseDto.newBuilder()
                .addAllItems(items)
                .setTotal(items.size())
                .build();
    }

    static ExportDto exportData(
            SdmxWebManager manager, String source, DataRequest request, String format, Map<String, String> properties)
            throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        FileFormatInfo info = manager.usingName(source).exportData(request, format, properties, content);
        return ExportDto.newBuilder()
                .setFormat(format.toLowerCase(Locale.ROOT))
                .setMediaType(info.getMediaType())
                .setFileExtension(stripDot(info.getFileExtension()))
                .setContent(ByteString.copyFrom(content.toByteArray()))
                .build();
    }

    static FileFormatInfo getExportInfo(SdmxWebManager manager, String format) {
        return Objects.requireNonNull(SdmxManager.getExportInfoOrNull(manager.getExportPersistence(format)));
    }

    static String toFormat(String format) {
        return format != null && !format.isBlank() ? format : DEFAULT_FORMAT;
    }

    private static ExportFormatDto fromPersistence(Persistence persistence) {
        FileFormatInfo info = Objects.requireNonNull(SdmxManager.getExportInfoOrNull(persistence));
        ExportFormatDto.Builder result = ExportFormatDto.newBuilder()
                .setFormat(SdmxManager.getExportFormatId(persistence))
                .setMediaType(info.getMediaType())
                .setFileExtension(stripDot(info.getFileExtension()))
                .addAllProperties(persistence.getPersistencePropertyNames());
        String description = info.getDescription();
        if (description != null) result.setDescription(description);
        return result.build();
    }

    // same convention as scripts: extension without leading dot
    static String stripDot(String fileExtension) {
        return fileExtension.startsWith(".") ? fileExtension.substring(1) : fileExtension;
    }
}
