package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.provider.ConnectionSupport;

@lombok.AllArgsConstructor
final class IneConnection implements Connection {

    @lombok.NonNull private final IneClient client;

    @lombok.NonNull private final Languages languages;

    @Override
    public @NonNull Collection<Database> getDatabases() throws IOException {
        return client.getOperations(languages);
    }

    @Override
    public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) throws IOException {
        if (database.equals(DatabaseRef.NO_DATABASE)) {
            throw new IOException("A database (operation code) must be specified");
        }
        return client.getTables(database.getId(), languages);
    }

    @Override
    public @NonNull MetaSet getMeta(@NonNull DatabaseRef database, @NonNull FlowRef flowRef)
            throws IOException, IllegalArgumentException {
        Flow flow = ConnectionSupport.getFlowFromFlows(database, flowRef, this, client);
        String tableId = IneClientConverter.flowRefToTableId(flowRef);
        Structure structure =
                client.getTable(tableId, languages).getStructures().get(0);
        return MetaSet.builder().flow(flow).structure(structure).build();
    }

    @Override
    public @NonNull DataSet getData(@NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query)
            throws IOException {
        String tableId = IneClientConverter.flowRefToTableId(flowRef);
        return client.getTable(tableId, languages).getDataSets().get(0).getData(query);
    }

    @Override
    public @NonNull Stream<Series> getDataStream(
            @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) throws IOException {
        String tableId = IneClientConverter.flowRefToTableId(flowRef);
        return client.getTable(tableId, languages).getDataSets().get(0).getData(query).stream();
    }

    @Override
    public @NonNull Collection<String> getAvailableDimensionCodes(
            @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Key constraints, int dimensionIndex)
            throws IOException, IllegalArgumentException {
        return ConnectionSupport.getAvailableDimensionCodes(this, database, flowRef, constraints, dimensionIndex);
    }

    @Override
    public @NonNull Set<Feature> getSupportedFeatures() {
        return EnumSet.of(Feature.DATA_QUERY_ALL_KEYWORD);
    }

    @Override
    public @NonNull Optional<URI> testConnection() throws IOException {
        return Optional.of(client.ping(languages));
    }

    @Override
    public void close() {}
}
