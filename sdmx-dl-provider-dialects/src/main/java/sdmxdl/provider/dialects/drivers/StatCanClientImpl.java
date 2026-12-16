package sdmxdl.provider.dialects.drivers;

import com.google.gson.*;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.lang.reflect.Type;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.http.*;
import nbbrd.io.http.ext.ThrowingStatusException;
import nbbrd.io.net.MediaType;
import org.jspecify.annotations.Nullable;
import sdmxdl.DataRepository;
import sdmxdl.EventListener;
import sdmxdl.Flow;
import sdmxdl.Languages;
import sdmxdl.provider.Marker;
import sdmxdl.web.HttpStatusException;

@lombok.AllArgsConstructor
final class StatCanClientImpl implements StatCanClient {

    @lombok.Getter
    private final Marker marker;

    private final URI endpoint;
    private final HttpClient client;
    private final @Nullable EventListener onEvent;

    @Override
    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        return Stream.of(getAllCubesListLite())
                .map(dataTable -> StatCanClientConverter.toDataFlow(dataTable, languages))
                .collect(Collectors.toList());
    }

    @Override
    public @NonNull DataRepository getStructAndData(int productId, @NonNull Languages languages) throws IOException {
        FullTableDownloadSDMX ref = getFullTableDownloadSDMX(productId);
        if (!FullTableDownloadSDMX.SUCCESS.equals(ref.getStatus())) {
            throw new IOException(
                    "Failed to get the SDMX archive of table " + productId + ": status '" + ref.getStatus() + "'");
        }
        File downloaded = getFullTableDownloadSDMX(ref);
        try {
            return StatCanClientConverter.toSdmxRepository(downloaded, productId, languages, this::reportEvent);
        } finally {
            Files.deleteIfExists(downloaded.toPath());
        }
    }

    private void reportEvent(String message) {
        if (onEvent != null) {
            onEvent.accept(marker.toString(), message);
        }
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint).path("getAllCubesListLite").build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse ignore = client.send(request)) {
            return request.getQuery();
        } catch (ThrowingStatusException ex) {
            throw new HttpStatusException(ex.getResponseCode(), request.getQuery(), ex);
        }
    }

    private DataTable[] getAllCubesListLite() throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint).path("getAllCubesListLite").build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (Reader reader = response.getBodyAsReader()) {
                return DataTable.parseAll(reader);
            }
        }
    }

    private FullTableDownloadSDMX getFullTableDownloadSDMX(int productId) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path("getFullTableDownloadSDMX")
                        .path(String.valueOf(productId))
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (Reader reader = response.getBodyAsReader()) {
                return FullTableDownloadSDMX.parseJson(reader);
            }
        }
    }

    private File getFullTableDownloadSDMX(FullTableDownloadSDMX ref) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(ref.getObject())
                .headers(HttpHeaders.builder().mediaType(ZIP_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (InputStream stream = response.getBody()) {
                Path result = Files.createTempFile("fullTable", ".zip");
                try {
                    Files.copy(stream, result, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ex) {
                    Files.deleteIfExists(result);
                    throw ex;
                }
                return result.toFile();
            }
        } catch (ThrowingStatusException ex) {
            throw new HttpStatusException(ex.getResponseCode(), request.getQuery(), ex);
        }
    }

    static final MediaType JSON_TYPE =
            MediaType.builder().type("application").subtype("json").build();

    static final MediaType ZIP_TYPE =
            MediaType.builder().type("application").subtype("zip").build();

    @VisibleForTesting
    @lombok.Value
    static class DataTable {

        int productId;
        String cubeTitleEn;
        String cubeTitleFr;

        static @NonNull DataTable[] parseAll(@NonNull Reader reader) {
            return GSON.fromJson(reader, DataTable[].class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(DataTable.class, (JsonDeserializer<DataTable>) DataTable::deserialize)
                .create();

        private static DataTable deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new DataTable(
                    x.get("productId").getAsInt(),
                    x.get("cubeTitleEn").getAsString(),
                    x.get("cubeTitleFr").getAsString());
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class FullTableDownloadSDMX {

        static final String SUCCESS = "SUCCESS";

        String status;
        URI object;

        public static @NonNull FullTableDownloadSDMX parseJson(@NonNull Reader reader) {
            return GSON.fromJson(reader, FullTableDownloadSDMX.class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(FullTableDownloadSDMX.class, (JsonDeserializer<FullTableDownloadSDMX>)
                        FullTableDownloadSDMX::deserialize)
                .create();

        private static FullTableDownloadSDMX deserialize(
                JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new FullTableDownloadSDMX(
                    x.get("status").getAsString(), URI.create(x.get("object").getAsString()));
        }
    }
}
