package sdmxdl.provider.dialects.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import nbbrd.io.http.HttpClient;
import nbbrd.io.http.HttpHeaders;
import nbbrd.io.http.HttpRequest;
import nbbrd.io.http.HttpResponse;
import nbbrd.io.net.MediaType;
import nbbrd.io.text.TextParser;
import org.junit.jupiter.api.Test;
import sdmxdl.DataRepository;
import sdmxdl.FlowRef;
import sdmxdl.Languages;
import sdmxdl.provider.Marker;

public class IneClientImplTest {

    @Test
    public void testOperationParseAll() throws IOException {
        TextParser<IneClientImpl.Operation[]> parser = TextParser.onParsingReader(IneClientImpl.Operation::parseAll);

        IneClientImpl.Operation[] ops =
                parser.parseResource(IneClientImplTest.class, "ine-operations.json", StandardCharsets.UTF_8);

        assertThat(ops).hasSizeGreaterThan(0);
        IneClientImpl.Operation first = ops[0];
        assertThat(first.getCod()).isNotBlank();
        assertThat(first.getNombre()).isNotBlank();
    }

    @Test
    public void testTableParseAll() throws IOException {
        TextParser<IneClientImpl.Table[]> parser = TextParser.onParsingReader(IneClientImpl.Table::parseAll);

        IneClientImpl.Table[] tables =
                parser.parseResource(IneClientImplTest.class, "ine-tables.json", StandardCharsets.UTF_8);

        assertThat(tables).hasSizeGreaterThan(0);
        IneClientImpl.Table first = tables[0];
        assertThat(first.getId()).isGreaterThan(0);
        assertThat(first.getNombre()).isNotBlank();
    }

    @Test
    public void testSeriesEntryParseAll() throws IOException {
        TextParser<IneClientImpl.SeriesEntry[]> parser =
                TextParser.onParsingReader(IneClientImpl.SeriesEntry::parseAll);

        IneClientImpl.SeriesEntry[] series =
                parser.parseResource(IneClientImplTest.class, "ine-series.json", StandardCharsets.UTF_8);

        assertThat(series).hasSizeGreaterThan(0);
        IneClientImpl.SeriesEntry first = series[0];
        assertThat(first.getCod()).isNotBlank();
        assertThat(first.getNombre()).isNotBlank();
        assertThat(first.getMetaData()).isNotEmpty();
        assertThat(first.getData()).isNotEmpty();
    }

    @Test
    public void tableRequestBuildsStructureAndDataFromOneResponse() throws IOException {
        List<URI> requests = new ArrayList<>();
        String json = " \n[{\"COD\":\"x\",\"Nombre\":\"Series\","
                + "\"MetaData\":[{\"Id\":42,\"T3_Variable\":\"Region\",\"Nombre\":\"Spain\"}],"
                + "\"Data\":[{\"Fecha\":\"2025-12-01T00:00:00+01:00\","
                + "\"T3_Periodo\":\"M12\",\"Valor\":1.5}]}]";
        IneClient client =
                new IneClientImpl(Marker.parse("test"), URI.create("https://example.test"), http(json, requests));

        DataRepository repository = client.getTable("50902", Languages.parse("es"));
        assertThat(requests).containsExactly(URI.create("https://example.test/ES/DATOS_TABLA/50902?tip=AM"));
        assertThat(repository.getStructures()).singleElement().satisfies(structure -> {
            assertThat(structure.getDimensions())
                    .singleElement()
                    .satisfies(dimension -> assertThat(dimension.getCodes()).containsEntry("42", "Spain"));
        });
        assertThat(repository.getDataSets()).singleElement().satisfies(dataSet -> {
            assertThat(dataSet.getRef()).isEqualTo(FlowRef.of("INE", "50902", "1.0"));
            assertThat(dataSet.getData()).singleElement().satisfies(series -> {
                assertThat(series.getKey().toString()).isEqualTo("42");
                assertThat(series.getObs())
                        .singleElement()
                        .satisfies(obs -> assertThat(obs.getValue()).isEqualTo(1.5));
            });
        });
    }

    @Test
    public void tableRequestReportsNonArrayResponse() {
        IneClient busy = new IneClientImpl(
                Marker.parse("test"),
                URI.create("https://example.test"),
                http("{\"status\":\"busy\"}", new ArrayList<>()));
        assertThatIOException()
                .isThrownBy(() -> busy.getTable("1", Languages.ANY))
                .withMessageContaining("INE did not return a JSON array")
                .withMessageContaining("busy");
        IneClient restricted = new IneClientImpl(
                Marker.parse("test"),
                URI.create("https://example.test"),
                http("{\"status\":\"restricciones de volumen\"}", new ArrayList<>()));
        assertThatIOException()
                .isThrownBy(() -> restricted.getTable("1", Languages.ANY))
                .withMessageContaining("INE refuses to serve this table")
                .withMessageContaining("restricciones de volumen");
    }

    private static HttpClient http(String json, List<URI> requests) {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        return new HttpClient() {
            public @NonNull String getDescription() {
                return "recording";
            }

            public @NonNull HttpResponse send(@NonNull HttpRequest request) {
                requests.add(request.getQuery());
                return new HttpResponse() {
                    public @NonNull MediaType getContentType() {
                        return MediaType.ANY_TYPE;
                    }

                    public long getContentLength() {
                        return body.length;
                    }

                    public @NonNull HttpHeaders getHeaders() {
                        return HttpHeaders.EMPTY;
                    }

                    public int getStatusCode() {
                        return 200;
                    }

                    public @NonNull InputStream getBody() {
                        return new ByteArrayInputStream(body);
                    }

                    public void close() {}
                };
            }
        };
    }
}
