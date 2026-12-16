package sdmxdl.provider.ri.drivers;

import static java.net.HttpURLConnection.HTTP_FORBIDDEN;
import static java.net.HttpURLConnection.HTTP_NOT_FOUND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static tests.sdmxdl.api.RepoSamples.BAD_CODELIST_REF;
import static tests.sdmxdl.api.RepoSamples.BAD_STRUCT_REF;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.MightBePromoted;
import nbbrd.io.function.IORunnable;
import nbbrd.io.function.IOSupplier;
import nbbrd.io.http.HttpClient;
import nbbrd.io.http.HttpHeaders;
import nbbrd.io.http.HttpRequest;
import nbbrd.io.http.HttpResponse;
import nbbrd.io.http.ext.ThrowingStatusException;
import nbbrd.io.net.MediaType;
import nbbrd.io.xml.Xml;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.format.xml.XmlMediaTypes;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import sdmxdl.web.HttpStatusException;
import tests.sdmxdl.api.ByteSource;
import tests.sdmxdl.format.xml.SdmxXmlSources;

public class RiRestClientTest {

    @Test
    public void flowsAndDataHandleNoResultsAndHttpErrors() throws IOException {
        RiRestClient notFound = of(onResponseError(HTTP_NOT_FOUND));
        DataRef ref = DataRef.of(tests.sdmxdl.api.RepoSamples.FLOW_REF, Query.ALL);
        assertThat(notFound.getFlows(Languages.ANY)).isEmpty();
        try (Stream<Series> data = notFound.getData(ref, tests.sdmxdl.api.RepoSamples.STRUCT, Languages.ANY)) {
            assertThat(data).isEmpty();
        }
        assertThat(notFound.testClient(Languages.ANY)).isPresent();

        RiRestClient forbidden = of(onResponseError(HTTP_FORBIDDEN));
        assertThatExceptionOfType(ThrowingStatusException.class).isThrownBy(() -> forbidden.getFlows(Languages.ANY));
        assertThatExceptionOfType(ThrowingStatusException.class)
                .isThrownBy(() -> forbidden.getData(ref, tests.sdmxdl.api.RepoSamples.STRUCT, Languages.ANY));
        assertThatExceptionOfType(HttpStatusException.class).isThrownBy(() -> forbidden.testClient(Languages.ANY));
    }

    @Test
    public void readsFlowsAndClosesResponse() throws IOException {
        AtomicInteger closed = new AtomicInteger();
        HttpClient http = new HttpClient() {
            @Override
            public @NonNull String getDescription() {
                return "flows";
            }

            @Override
            public @NonNull HttpResponse send(@NonNull HttpRequest request) {
                return MockedResponse.builder()
                        .body(SdmxXmlSources.ECB_DATAFLOWS::openStream)
                        .mediaType(() -> Xml.APPLICATION_XML_UTF_8)
                        .onClose(closed::incrementAndGet)
                        .build();
            }
        };
        assertThat(of(http).getFlows(Languages.parse("fr"))).isNotEmpty();
        assertThat(closed).hasValue(1);
    }

    @Test
    public void readsDataWithRequestLanguageAndClosesResponse() throws IOException {
        Structure structure = of(onResponseStream(SdmxXmlSources.ECB_DATA_STRUCTURE))
                .getStructure(StructureRef.of("ECB", "ECB_AME1", "1.0"), Languages.ANY);
        AtomicInteger closed = new AtomicInteger();
        List<String> headers = new ArrayList<>();
        HttpClient http = new HttpClient() {
            @Override
            public @NonNull String getDescription() {
                return "data";
            }

            @Override
            public @NonNull HttpResponse send(@NonNull HttpRequest request) {
                headers.add(request.getHeaders().firstValue("Accept-Language").orElse(""));
                return MockedResponse.builder()
                        .body(SdmxXmlSources.ECB_DATA::openStream)
                        .mediaType(() -> XmlMediaTypes.GENERIC_DATA_21)
                        .onClose(closed::incrementAndGet)
                        .build();
            }
        };
        try (Stream<Series> data = of(http).getData(
                        DataRef.of(FlowRef.of("ECB", "ECB_AME1", "1.0"), Query.ALL),
                        structure,
                        Languages.parse("fr"))) {
            assertThat(data).isNotEmpty();
        }
        assertThat(headers).containsExactly("fr");
        assertThat(closed).hasValue(1);
    }

    @Test
    public void testGetStructure() throws IOException {
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> of(onResponseError(HTTP_NOT_FOUND)).getStructure(BAD_STRUCT_REF, Languages.ANY))
                .withMessageContaining(BAD_STRUCT_REF.toString());

        assertThatExceptionOfType(ThrowingStatusException.class)
                .isThrownBy(() -> of(onResponseError(HTTP_FORBIDDEN)).getStructure(BAD_STRUCT_REF, Languages.ANY))
                .withMessageContaining(String.valueOf(HTTP_FORBIDDEN));

        StructureRef ref = StructureRef.of("ECB", "ECB_AME1", "1.0");
        assertThat(of(onResponseStream(SdmxXmlSources.ECB_DATA_STRUCTURE)).getStructure(ref, Languages.ANY))
                .satisfies(dsd -> {
                    assertThat(dsd.getRef()).isEqualTo(ref);
                    assertThat(dsd.getDimensions()).hasSize(7);
                });
    }

    @Test
    public void testGetCodelist() throws IOException {
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> of(onResponseError(HTTP_NOT_FOUND)).getCodelist(BAD_CODELIST_REF, Languages.ANY))
                .withMessageContaining(BAD_CODELIST_REF.toString());

        assertThatExceptionOfType(ThrowingStatusException.class)
                .isThrownBy(() -> of(onResponseError(HTTP_FORBIDDEN)).getCodelist(BAD_CODELIST_REF, Languages.ANY))
                .withMessageContaining(String.valueOf(HTTP_FORBIDDEN));

        CodelistRef ref = CodelistRef.of("ECB", "CL_AME_AGG_METHOD", "1.0");
        assertThat(of(onResponseStream(SdmxXmlSources.ECB_DATA_STRUCTURE)).getCodelist(ref, Languages.ANY))
                .isEqualTo(Codelist.builder()
                        .ref(ref)
                        .code("0", "Standard aggregation")
                        .code("1", "Weighted mean by GDP, weights in current euro")
                        .code("2", "Weighted mean by GDP, weights in current PPS")
                        .code("3", "Weighted mean by private consumption in euro")
                        .code("4", "Weighted mean by private consumption in PPS")
                        .build());
    }

    @Test
    public void testRequestLanguagesAreSelectedPerCall() throws IOException {
        List<String> headers = new ArrayList<>();
        HttpClient http = new HttpClient() {
            @Override
            public @NonNull String getDescription() {
                return "recording";
            }

            @Override
            public @NonNull HttpResponse send(@NonNull HttpRequest request) throws IOException {
                headers.add(request.getHeaders().firstValue("Accept-Language").orElse(""));
                return MockedResponse.builder()
                        .body(SdmxXmlSources.ECB_DATA_STRUCTURE::openStream)
                        .mediaType(() -> Xml.APPLICATION_XML_UTF_8)
                        .build();
            }
        };
        RiRestClient client = of(http);
        StructureRef ref = StructureRef.of("ECB", "ECB_AME1", "1.0");
        client.getStructure(ref, Languages.parse("fr"));
        client.getStructure(ref, Languages.parse("en"));
        assertThat(headers).containsExactly("fr", "en");
    }

    private static RiRestClient of(HttpClient executor) {
        return RiRestClient.builder()
                .marker(Marker.parse("abc"))
                .endpoint(URI.create("http://localhost"))
                .httpClient(executor)
                .supportedFeatures(EnumSet.of(Feature.DATA_QUERY_ALL_KEYWORD, Feature.DATA_QUERY_DETAIL))
                .build();
    }

    private static HttpClient onResponseError(int responseCode) {
        return new HttpClient() {

            @Override
            public @NonNull String getDescription() {
                return "";
            }

            @Override
            public @NonNull HttpResponse send(@NonNull HttpRequest httpRequest) throws IOException {
                throw new ThrowingStatusException(responseCode);
            }
        };
    }

    private static HttpClient onResponseStream(ByteSource byteSource) {
        return new HttpClient() {
            @Override
            public @NonNull String getDescription() {
                return "";
            }

            @Override
            public @NonNull HttpResponse send(@NonNull HttpRequest httpRequest) throws IOException {
                return MockedResponse.builder()
                        .body(byteSource::openStream)
                        .mediaType(() -> Xml.APPLICATION_XML_UTF_8)
                        .build();
            }
        };
    }

    @MightBePromoted
    @lombok.Builder
    private static final class MockedResponse implements HttpResponse {

        public static MockedResponse ofBody(IOSupplier<InputStream> body) {
            return builder().body(body).build();
        }

        @lombok.Builder.Default
        private final IOSupplier<MediaType> mediaType = IOSupplier.of(MediaType.ANY_TYPE);

        @lombok.Builder.Default
        private final IOSupplier<InputStream> body = MockedResponse::emptyInputStream;

        @lombok.Builder.Default
        private final IORunnable onClose = IORunnable.noOp();

        @Override
        public @NonNull MediaType getContentType() throws IOException {
            return mediaType.getWithIO();
        }

        @Override
        public long getContentLength() throws IOException {
            return NO_CONTENT_LENGTH;
        }

        @Override
        public @NonNull HttpHeaders getHeaders() throws IOException {
            return HttpHeaders.EMPTY;
        }

        @Override
        public int getStatusCode() throws IOException {
            return NO_STATUS_CODE;
        }

        @Override
        public @NonNull InputStream getBody() throws IOException {
            return body.getWithIO();
        }

        @Override
        public void close() throws IOException {
            onClose.runWithIO();
        }

        @MightBePromoted
        private static InputStream emptyInputStream() {
            return new ByteArrayInputStream(new byte[0]);
        }
    }
}
