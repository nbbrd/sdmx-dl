package sdmxdl.provider.px.drivers;

import internal.sdmxdl.provider.px.drivers.PxConverter;
import java.io.IOException;
import java.net.URI;
import java.util.Collection;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.NonNegative;
import sdmxdl.*;
import sdmxdl.format.DataCursor;
import sdmxdl.provider.ConnectionSupport;

@lombok.AllArgsConstructor
final class PxWebConnection implements Connection {

    @NonNull private final PxWebClient client;

    @NonNull private final Languages languages;

    @Override
    public @NonNull Optional<URI> testConnection() throws IOException {
        return Optional.of(client.ping(languages));
    }

    @Override
    public @NonNull Collection<Database> getDatabases() throws IOException {
        return client.getDataBases(languages);
    }

    @Override
    public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) throws IOException {
        checkDatabase(database);
        return client.getTables(database.getId(), languages);
    }

    @Override
    public @NonNull MetaSet getMeta(@NonNull DatabaseRef database, @NonNull FlowRef flowRef)
            throws IOException, IllegalArgumentException {
        checkDatabase(database);
        String tablePath = PxConverter.flowRefToTablePath(flowRef);
        return MetaSet.builder()
                .flow(ConnectionSupport.getFlowFromFlows(database, flowRef, this, client))
                .structure(client.getMeta(database.getId(), tablePath, languages))
                .build();
    }

    @Override
    public @NonNull DataSet getData(@NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query)
            throws IOException, IllegalArgumentException {
        checkDatabase(database);
        return ConnectionSupport.getDataSetFromStream(database, flowRef, query, this);
    }

    @Override
    public @NonNull Stream<Series> getDataStream(
            @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query)
            throws IOException, IllegalArgumentException {
        checkDatabase(database);
        String tablePath = PxConverter.flowRefToTablePath(flowRef);
        Structure dsd = client.getMeta(database.getId(), tablePath, languages);
        DataCursor dataCursor = client.getData(database.getId(), tablePath, dsd, query.getKey(), languages);
        return query.execute(dataCursor.asCloseableStream());
    }

    @Override
    public @NonNull Collection<String> getAvailableDimensionCodes(
            @NonNull DatabaseRef database,
            @NonNull FlowRef flowRef,
            @NonNull Key constraints,
            @NonNegative int dimensionIndex)
            throws IOException, IllegalArgumentException {
        return ConnectionSupport.getAvailableDimensionCodes(this, database, flowRef, constraints, dimensionIndex);
    }

    @Override
    public @NonNull Set<Feature> getSupportedFeatures() {
        return Collections.emptySet();
    }

    @Override
    public void close() {}

    private void checkDatabase(DatabaseRef database) throws IOException {
        if (database.equals(DatabaseRef.NO_DATABASE)) {
            throw new IOException("Database reference is required");
        }
    }
}
