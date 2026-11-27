package tests.sdmxdl.ext;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.assertj.core.api.SoftAssertions;
import sdmxdl.HasPersistence;
import sdmxdl.ext.FileFormat;

@lombok.experimental.UtilityClass
public class FileFormatAssert {

    @SuppressWarnings("DataFlowIssue")
    public <T extends HasPersistence> void assertCompliance(
            SoftAssertions s, FileFormat<T> fileFormat, T data, boolean supported) throws IOException {
        s.assertThat(fileFormat.getFileExtension()).isNotNull();
        s.assertThat(fileFormat.getMediaType()).isNotBlank().doesNotContain(";");
        s.assertThat(fileFormat.isParsingSupported() || fileFormat.isFormattingSupported())
                .describedAs("Supported in at least one direction")
                .isEqualTo(supported);

        Path tmpFile = Files.createTempFile("store", "load");
        try {
            s.assertThatNullPointerException().isThrownBy(() -> fileFormat.formatPath(null, tmpFile));
            s.assertThatNullPointerException().isThrownBy(() -> fileFormat.formatPath(data, null));
            s.assertThatNullPointerException().isThrownBy(() -> fileFormat.parsePath(null));

            s.assertThatNullPointerException()
                    .isThrownBy(() -> fileFormat.formatStream(null, new ByteArrayOutputStream()));
            s.assertThatNullPointerException().isThrownBy(() -> fileFormat.formatStream(data, null));
            s.assertThatNullPointerException().isThrownBy(() -> fileFormat.parseStream(null));

            if (fileFormat.isFormattingSupported()) {
                if (fileFormat.isParsingSupported()) {
                    s.assertThat(storeLoadPath(fileFormat, data, tmpFile))
                            .isEqualTo(data)
                            .isNotSameAs(data);

                    s.assertThat(storeLoadStream(fileFormat, data))
                            .isEqualTo(data)
                            .isNotSameAs(data);
                } else {
                    s.assertThatCode(() -> fileFormat.formatPath(data, tmpFile)).doesNotThrowAnyException();
                    s.assertThatIOException().isThrownBy(() -> fileFormat.parsePath(tmpFile));

                    s.assertThatCode(() -> fileFormat.formatStream(data, new ByteArrayOutputStream()))
                            .doesNotThrowAnyException();
                    s.assertThatIOException()
                            .isThrownBy(() -> fileFormat.parseStream(new ByteArrayInputStream(new byte[0])));
                }
            } else {
                s.assertThatIOException().isThrownBy(() -> fileFormat.formatPath(data, tmpFile));

                s.assertThatIOException().isThrownBy(() -> fileFormat.formatStream(data, new ByteArrayOutputStream()));
            }
        } finally {
            Files.deleteIfExists(tmpFile);
        }
    }

    private static <T extends HasPersistence> T storeLoadPath(FileFormat<T> fileFormat, T data, Path tmpFile)
            throws IOException {
        fileFormat.formatPath(data, tmpFile);
        return fileFormat.parsePath(tmpFile);
    }

    private static <T extends HasPersistence> T storeLoadStream(FileFormat<T> fileFormat, T data) throws IOException {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            fileFormat.formatStream(data, output);
            try (ByteArrayInputStream input = new ByteArrayInputStream(output.toByteArray())) {
                return fileFormat.parseStream(input);
            }
        }
    }
}
