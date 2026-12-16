package sdmxdl.provider.dialects.drivers;

import static sdmxdl.provider.dialects.drivers.UisClientConverter.AGENCY;
import static sdmxdl.provider.dialects.drivers.UisClientConverter.VERSION;

import com.google.gson.*;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.http.*;
import nbbrd.io.http.ext.ThrowingStatusException;
import nbbrd.io.net.MediaType;
import sdmxdl.*;
import sdmxdl.provider.Marker;
import sdmxdl.web.HttpStatusException;

@lombok.AllArgsConstructor
final class UisClientImpl implements UisClient {

    @lombok.Getter
    private final Marker marker;

    private final URI endpoint;
    private final HttpClient client;

    @Override
    public @NonNull List<Flow> getIndicators(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path("api")
                        .path("public")
                        .path("definitions")
                        .path("indicators")
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (Reader reader = response.getBodyAsReader()) {
                return UisClientConverter.toFlows(Indicator.parseAll(reader));
            }
        }
    }

    @Override
    public @NonNull Structure getStructure(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path("api")
                        .path("public")
                        .path("definitions")
                        .path("geounits")
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (Reader reader = response.getBodyAsReader()) {
                return UisClientConverter.toStructure(GeoUnit.parseAll(reader));
            }
        }
    }

    @Override
    public @NonNull DataSet getData(@NonNull String indicatorCode, @NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path("api")
                        .path("public")
                        .path("data")
                        .path("indicators")
                        .param("indicator", indicatorCode)
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (Reader reader = response.getBodyAsReader()) {
                return UisClientConverter.toDataSet(
                        FlowRef.of(AGENCY, indicatorCode, VERSION),
                        IndicatorDataResponse.parse(reader).getRecordsOrThrow(indicatorCode));
            }
        }
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path("api")
                        .path("public")
                        .path("versions")
                        .path("default")
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse ignore = client.send(request)) {
            return request.getQuery();
        } catch (ThrowingStatusException ex) {
            throw new HttpStatusException(ex.getResponseCode(), request.getQuery(), ex);
        }
    }

    static final MediaType JSON_TYPE =
            MediaType.builder().type("application").subtype("json").build();

    @VisibleForTesting
    @lombok.Value
    static class Indicator {

        String indicatorCode;
        String name;
        String theme;

        static @NonNull Indicator[] parseAll(@NonNull Reader reader) {
            return GSON.fromJson(reader, Indicator[].class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(Indicator.class, (JsonDeserializer<Indicator>) Indicator::deserialize)
                .create();

        private static Indicator deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new Indicator(
                    x.get("indicatorCode").getAsString(),
                    x.get("name").getAsString(),
                    x.get("theme").getAsString());
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class GeoUnit {

        String id;
        String name;
        String type;

        static @NonNull GeoUnit[] parseAll(@NonNull Reader reader) {
            return GSON.fromJson(reader, GeoUnit[].class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(GeoUnit.class, (JsonDeserializer<GeoUnit>) GeoUnit::deserialize)
                .create();

        private static GeoUnit deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new GeoUnit(
                    x.get("id").getAsString(),
                    x.get("name").getAsString(),
                    x.get("type").getAsString());
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class IndicatorRecord {

        String indicatorId;
        String geoUnit;
        int year;
        Double value;
        String magnitude;
        String qualifier;
    }

    @VisibleForTesting
    @lombok.Value
    static class IndicatorDataResponse {

        List<String> hints;
        List<IndicatorRecord> records;

        @NonNull List<IndicatorRecord> getRecordsOrThrow(@NonNull String indicatorCode) throws IOException {
            if (records.isEmpty() && !hints.isEmpty()) {
                throw new IOException(
                        "UIS provides no data for indicator '" + indicatorCode + "': " + String.join("; ", hints));
            }
            return records;
        }

        static @NonNull IndicatorDataResponse parse(@NonNull Reader reader) {
            return GSON.fromJson(reader, IndicatorDataResponse.class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(IndicatorDataResponse.class, (JsonDeserializer<IndicatorDataResponse>)
                        IndicatorDataResponse::deserialize)
                .registerTypeAdapter(IndicatorRecord.class, (JsonDeserializer<IndicatorRecord>)
                        IndicatorDataResponse::deserializeRecord)
                .create();

        private static IndicatorDataResponse deserialize(
                JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            List<String> hints = new ArrayList<>();
            JsonArray hintArray = x.getAsJsonArray("hints");
            if (hintArray != null) {
                for (JsonElement element : hintArray) {
                    JsonObject hint = element.getAsJsonObject();
                    hints.add(hint.get("code").getAsString() + ": "
                            + hint.get("message").getAsString());
                }
            }
            List<IndicatorRecord> records = new ArrayList<>();
            for (JsonElement element : x.getAsJsonArray("records")) {
                records.add(context.deserialize(element, IndicatorRecord.class));
            }
            return new IndicatorDataResponse(hints, records);
        }

        private static IndicatorRecord deserializeRecord(
                JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new IndicatorRecord(
                    x.get("indicatorId").getAsString(),
                    x.get("geoUnit").getAsString(),
                    x.get("year").getAsInt(),
                    x.get("value").isJsonNull() ? null : x.get("value").getAsDouble(),
                    x.get("magnitude").isJsonNull() ? null : x.get("magnitude").getAsString(),
                    x.get("qualifier").isJsonNull() ? null : x.get("qualifier").getAsString());
        }
    }
}
