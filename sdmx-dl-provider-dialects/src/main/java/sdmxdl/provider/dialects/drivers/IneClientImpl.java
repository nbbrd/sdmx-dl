package sdmxdl.provider.dialects.drivers;

import com.google.gson.*;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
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
final class IneClientImpl implements IneClient {

    static final MediaType JSON_TYPE =
            MediaType.builder().type("application").subtype("json").build();

    @lombok.Getter
    private final Marker marker;

    private final URI endpoint;
    private final HttpClient client;

    // INE occasionally answers HTTP 200 with a status object instead of the expected JSON array
    // while it computes/caches a (usually large) table, e.g.
    // {"status":"Peticion en proceso. Actualice pagina pasados unos minutos."}. We peek only the
    // first non-whitespace character and, if it is not '[', raise a clean, retryable IOException.
    // The character is pushed back so the (possibly very large) body can then be streamed straight
    // to the parser WITHOUT buffering it all in memory (buffering huge tables caused OutOfMemory).
    private @NonNull Reader openArrayReader(@NonNull HttpResponse response) throws IOException {
        java.io.PushbackReader reader = new java.io.PushbackReader(response.getBodyAsReader(), 1);
        int c;
        do {
            c = reader.read();
        } while (c != -1 && Character.isWhitespace(c));
        if (c != '[') {
            StringBuilder snippet = new StringBuilder();
            if (c != -1) {
                snippet.append((char) c);
                for (int i = 0; i < 160; i++) {
                    int next = reader.read();
                    if (next == -1) break;
                    snippet.append((char) next);
                }
            }
            reader.close();
            if (snippet.indexOf(IneClientConverter.VOLUME_RESTRICTION_STATUS) != -1) {
                throw new IOException(
                        "INE refuses to serve this table through its API because of its volume: " + snippet);
            }
            throw new IOException("INE did not return a JSON array (service busy or table unavailable): " + snippet);
        }
        reader.unread(c);
        return reader;
    }

    @Override
    public @NonNull List<Database> getOperations(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path(IneClientConverter.toLangCode(languages))
                        .path("OPERACIONES_DISPONIBLES")
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (Reader reader = openArrayReader(response)) {
                return IneClientConverter.toOperationList(Operation.parseAll(reader));
            }
        }
    }

    @Override
    public @NonNull List<Flow> getTables(@NonNull String opCode, @NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path(IneClientConverter.toLangCode(languages))
                        .path("TABLAS_OPERACION")
                        .path(opCode)
                        .param("tip", "A")
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse response = client.send(request)) {
            try (Reader reader = openArrayReader(response)) {
                return IneClientConverter.toTableList(Table.parseAll(reader), opCode);
            }
        }
    }

    @Override
    public @NonNull DataRepository getTable(@NonNull String tableId, @NonNull Languages languages) throws IOException {
        // Friendly+metadata mode (tip=AM) is required: the per-series MetaData array
        // (T3_Variable / value Id) is what allows the series key to be reconstructed. The full
        // response (no nult) is used for BOTH the structure and the data so that they are always
        // consistent, since INE may otherwise return different variable labels between calls.
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path(IneClientConverter.toLangCode(languages))
                        .path("DATOS_TABLA")
                        .path(tableId)
                        .param("tip", "AM")
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        FlowRef flowRef = FlowRef.of(IneClientConverter.AGENCY, tableId, IneClientConverter.VERSION);
        try (HttpResponse response = client.send(request)) {
            try (Reader reader = openArrayReader(response)) {
                SeriesEntry[] series = SeriesEntry.parseAll(reader);
                return DataRepository.builder()
                        .structure(IneClientConverter.toStructure(series, tableId))
                        .dataSet(IneClientConverter.buildDataSet(flowRef, series))
                        .build();
            }
        }
    }

    @Override
    public @NonNull URI ping(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpRequest.builder()
                .query(UriQueryBuilder.of(endpoint)
                        .path(IneClientConverter.toLangCode(languages))
                        .path("OPERACIONES_DISPONIBLES")
                        .build())
                .headers(HttpHeaders.builder().mediaType(JSON_TYPE).build())
                .build();

        try (HttpResponse ignore = client.send(request)) {
            return request.getQuery();
        } catch (ThrowingStatusException ex) {
            throw new HttpStatusException(ex.getResponseCode(), request.getQuery(), ex);
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class Operation {

        int id;
        String cod;
        String codigo;
        String nombre;

        static @NonNull Operation[] parseAll(@NonNull Reader reader) {
            return GSON.fromJson(reader, Operation[].class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(Operation.class, (JsonDeserializer<Operation>) Operation::deserialize)
                .create();

        private static Operation deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new Operation(
                    x.get("Id").getAsInt(),
                    x.get("Cod_IOE").getAsString(),
                    x.get("Codigo").getAsString(),
                    x.get("Nombre").getAsString());
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class Table {

        int id;
        String nombre;
        // Distinguishing fields: many INE tables share an identical Nombre (e.g. all 9 IPS
        // tables), so these are needed to tell them apart (frequency, base-year/classification
        // variant, publication, covered period). They may be absent in older responses.
        @org.jspecify.annotations.Nullable String codigo;

        @org.jspecify.annotations.Nullable String periodicidad;

        @org.jspecify.annotations.Nullable String publicacion;

        @org.jspecify.annotations.Nullable String periodoIni;

        @org.jspecify.annotations.Nullable String anyoIni;

        @org.jspecify.annotations.Nullable String periodoFin;

        @org.jspecify.annotations.Nullable String anyoFin;

        static @NonNull Table[] parseAll(@NonNull Reader reader) {
            return GSON.fromJson(reader, Table[].class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(Table.class, (JsonDeserializer<Table>) Table::deserialize)
                .create();

        private static Table deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();
            return new Table(
                    x.get("Id").getAsInt(),
                    x.get("Nombre").getAsString(),
                    stringOrNull(x, "Codigo"),
                    stringOrNull(x, "T3_Periodicidad"),
                    stringOrNull(x, "T3_Publicacion"),
                    stringOrNull(x, "T3_Periodo_ini"),
                    stringOrNull(x, "Anyo_Periodo_ini"),
                    stringOrNull(x, "T3_Periodo_fin"),
                    stringOrNull(x, "Anyo_Periodo_fin"));
        }

        @org.jspecify.annotations.Nullable private static String stringOrNull(JsonObject x, String field) {
            JsonElement elem = x.get(field);
            if (elem == null || elem.isJsonNull()) {
                return null;
            }
            String value = elem.getAsString().trim();
            return value.isEmpty() ? null : value;
        }
    }

    @VisibleForTesting
    @lombok.Value
    static class MetaValue {

        int id;
        String variable;
        String nombre;

        @org.jspecify.annotations.Nullable String codigo;
    }

    @VisibleForTesting
    @lombok.Value
    static class ObsData {

        String fecha;

        @org.jspecify.annotations.Nullable Double valor;

        @org.jspecify.annotations.Nullable String periodo;

        @org.jspecify.annotations.Nullable String tipoDato;
    }

    @VisibleForTesting
    @lombok.Value
    static class SeriesEntry {

        String cod;
        String nombre;
        List<MetaValue> metaData;
        List<ObsData> data;

        static @NonNull SeriesEntry[] parseAll(@NonNull Reader reader) {
            return GSON.fromJson(reader, SeriesEntry[].class);
        }

        private static final Gson GSON = new GsonBuilder()
                .registerTypeAdapter(SeriesEntry.class, (JsonDeserializer<SeriesEntry>) SeriesEntry::deserialize)
                .create();

        private static SeriesEntry deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            JsonObject x = json.getAsJsonObject();

            List<MetaValue> metaData = new ArrayList<>();
            JsonElement metaElem = x.has("MetaData") ? x.get("MetaData") : x.get("Metadata");
            if (metaElem != null && metaElem.isJsonArray()) {
                for (JsonElement elem : metaElem.getAsJsonArray()) {
                    metaData.add(parseMetaValue(elem.getAsJsonObject()));
                }
            }

            List<ObsData> data = new ArrayList<>();
            JsonElement dataElem = x.get("Data");
            if (dataElem != null && dataElem.isJsonArray()) {
                for (JsonElement elem : dataElem.getAsJsonArray()) {
                    data.add(parseObsData(elem.getAsJsonObject()));
                }
            }

            return new SeriesEntry(
                    stringOrEmpty(x, "COD"),
                    stringOrEmpty(x, "Nombre"),
                    Collections.unmodifiableList(metaData),
                    Collections.unmodifiableList(data));
        }

        // DATOS_TABLA (tip=AM) metadata entry: the variable is exposed as the string
        // field "T3_Variable" (its name), while the value carries its own numeric "Id".
        private static MetaValue parseMetaValue(JsonObject x) {
            return new MetaValue(
                    x.get("Id").getAsInt(),
                    stringOrEmpty(x, "T3_Variable"),
                    stringOrEmpty(x, "Nombre"),
                    stringOrNull(x, "Codigo"));
        }

        private static ObsData parseObsData(JsonObject x) {
            JsonElement valorElem = x.get("Valor");
            Double valor = (valorElem == null || valorElem.isJsonNull()) ? null : valorElem.getAsDouble();
            return new ObsData(
                    stringOrNull(x, "Fecha"), valor, stringOrNull(x, "T3_Periodo"), stringOrNull(x, "T3_TipoDato"));
        }

        @org.jspecify.annotations.Nullable private static String stringOrNull(JsonObject x, String field) {
            JsonElement elem = x.get(field);
            return (elem == null || elem.isJsonNull()) ? null : elem.getAsString();
        }

        private static String stringOrEmpty(JsonObject x, String field) {
            String value = stringOrNull(x, field);
            return value != null ? value : "";
        }
    }
}
