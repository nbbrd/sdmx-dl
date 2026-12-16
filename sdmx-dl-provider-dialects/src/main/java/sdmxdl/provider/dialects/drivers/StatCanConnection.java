package sdmxdl.provider.dialects.drivers;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.NonNegative;
import sdmxdl.*;
import sdmxdl.provider.CommonSdmxExceptions;
import sdmxdl.provider.ConnectionSupport;

@lombok.AllArgsConstructor
final class StatCanConnection implements Connection {

    @lombok.NonNull private final StatCanClient client;

    @lombok.NonNull private final Languages languages;

    @Override
    public @NonNull Collection<Database> getDatabases() throws IOException {
        return Collections.emptyList();
    }

    @Override
    public @NonNull Collection<Flow> getFlows(@NonNull DatabaseRef database) throws IOException {
        return client.getFlows(languages);
    }

    @Override
    public @NonNull MetaSet getMeta(@NonNull DatabaseRef database, @NonNull FlowRef flowRef)
            throws IOException, IllegalArgumentException {
        StatCanClientConverter.DATAFLOW_REF_VALIDATOR.checkValidity(flowRef);
        Flow flow = ConnectionSupport.getFlowFromFlows(database, flowRef, this, client);

        int productId = StatCanClientConverter.fromDataflowRef(flowRef);
        StructureRef dsdRef = StatCanClientConverter.toDataStructureRef(productId);
        Structure structure = client.getStructAndData(productId, languages)
                .getStructure(dsdRef)
                .orElseThrow(() -> CommonSdmxExceptions.missingStructure(client, dsdRef));

        return MetaSet.builder().flow(flow).structure(structure).build();
    }

    private DataSet getDataSet(DatabaseRef database, FlowRef ref) throws IOException {
        StatCanClientConverter.DATAFLOW_REF_VALIDATOR.checkValidity(ref);
        ConnectionSupport.getFlowFromFlows(database, ref, this, client);

        int productId = StatCanClientConverter.fromDataflowRef(ref);
        return client.getStructAndData(productId, languages)
                .getDataSet(ref)
                .orElseThrow(() -> new IOException("STATCAN provides no SDMX data for table " + productId
                        + ": its archive only contains the data structure"));
    }

    @Override
    public @NonNull DataSet getData(@NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query)
            throws IOException {
        return getDataSet(database, flowRef).getData(query);
    }

    @Override
    public @NonNull Stream<Series> getDataStream(
            @NonNull DatabaseRef database, @NonNull FlowRef flowRef, @NonNull Query query) throws IOException {
        return getDataSet(database, flowRef).getDataStream(query);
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
        return EnumSet.allOf(Feature.class);
    }

    @Override
    public @NonNull Optional<URI> testConnection() throws IOException {
        return Optional.of(client.ping(languages));
    }

    @Override
    public void close() {}
}
