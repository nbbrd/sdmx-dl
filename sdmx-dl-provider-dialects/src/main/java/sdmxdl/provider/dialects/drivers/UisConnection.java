package sdmxdl.provider.dialects.drivers;

import static java.util.Collections.emptyList;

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
final class UisConnection implements Connection {

    @lombok.NonNull private final UisClient client;

    @lombok.NonNull private final Languages languages;

    @Override
    public @NonNull Collection<Database> getDatabases() {
        return emptyList();
    }

    @Override
    public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) throws IOException {
        return client.getIndicators(languages);
    }

    @Override
    public @NonNull MetaSet getMeta(@NonNull DatabaseRef database, @NonNull FlowRef flowRef)
            throws IOException, IllegalArgumentException {
        Flow flow = ConnectionSupport.getFlowFromFlows(database, flowRef, this, client);
        Structure structure = client.getStructure(languages);
        return MetaSet.builder().flow(flow).structure(structure).build();
    }

    @Override
    public @NonNull DataSet getData(@NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query)
            throws IOException {
        return client.getData(flowRef.getId(), languages).getData(query);
    }

    @Override
    public @NonNull Stream<Series> getDataStream(
            @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) throws IOException {
        return client.getData(flowRef.getId(), languages).getData(query).stream();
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
