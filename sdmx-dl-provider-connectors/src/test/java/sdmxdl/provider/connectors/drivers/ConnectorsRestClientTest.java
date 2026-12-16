package sdmxdl.provider.connectors.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static tests.sdmxdl.api.RepoSamples.*;

import it.bancaditalia.oss.sdmx.api.DataFlowStructure;
import it.bancaditalia.oss.sdmx.api.Dataflow;
import it.bancaditalia.oss.sdmx.api.PortableTimeSeries;
import it.bancaditalia.oss.sdmx.api.SDMXReference;
import it.bancaditalia.oss.sdmx.client.Provider;
import it.bancaditalia.oss.sdmx.client.RestSdmx21Client;
import it.bancaditalia.oss.sdmx.exceptions.SdmxException;
import it.bancaditalia.oss.sdmx.exceptions.SdmxExceptionFactory;
import it.bancaditalia.oss.sdmx.util.LocalizedText;
import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.format.ObsParser;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;

public class ConnectorsRestClientTest {

    @Test
    public void delegatesRequestsAndMapsResults() throws Exception {
        FakeConnector connector = new FakeConnector();
        ConnectorsRestClient client = new ConnectorsRestClient(Marker.parse("test"), connector, ObsParser::newDefault);
        Languages languages = Languages.parse("fr");

        assertThat(client.getFlows(languages))
                .containsExactly(FLOW.toBuilder().description(null).build());
        assertThat(client.getStructure(STRUCT_REF, languages).getRef()).isEqualTo(STRUCT_REF);
        assertThat(client.getCodelist(CL_REF1, languages)).isEqualTo(CL1);
        assertThat(client.testClient(languages)).isEmpty();
        assertThat(client.getSupportedFeatures())
                .containsExactlyInAnyOrder(Feature.DATA_QUERY_ALL_KEYWORD, Feature.DATA_QUERY_DETAIL);
        assertThat(client.isTrailingWildcardsSupported()).isFalse();
        DataRef ref = DataRef.of(
                FLOW_REF,
                Query.builder().key(K1).detail(Detail.SERIES_KEYS_ONLY).build());
        try (Stream<Series> data = client.getData(ref, STRUCT, languages)) {
            assertThat(data).isEmpty();
        }
        assertThat(connector.key).isEqualTo(K1.toString());
        assertThat(connector.keysOnly).isTrue();
        assertThat(connector.flow.getFullIdentifier()).isEqualTo(FLOW_REF.toString());
        assertThat(connector.structure.getId()).isEqualTo(STRUCT_REF.getId());
        Map<String, String> codes = connector.structure.getDimensions().get(0).getCodeList();
        assertThat(codes).containsAllEntriesOf(CL1.getCodes());
        connector.detailSupported = false;
        assertThat(client.getSupportedFeatures()).containsExactly(Feature.DATA_QUERY_ALL_KEYWORD);
        try (Stream<Series> data = client.getData(DataRef.of(FLOW_REF, Query.ALL), STRUCT, languages)) {
            assertThat(data).isEmpty();
        }
        assertThat(connector.keysOnly).isFalse();
    }

    @Test
    public void mapsNoDataAndWrapsConnectorFailures() throws Exception {
        FakeConnector connector = new FakeConnector();
        ConnectorsRestClient client = new ConnectorsRestClient(Marker.parse("test"), connector, ObsParser::newDefault);
        DataRef ref = DataRef.of(FLOW_REF, Query.ALL);
        connector.failure = SdmxExceptionFactory.createRestException(404, new IOException("missing"), null);
        try (Stream<Series> data = client.getData(ref, STRUCT, Languages.ANY)) {
            assertThat(data).isEmpty();
        }
        connector.failure = SdmxExceptionFactory.wrap(new IOException("offline"));
        assertThatIOException().isThrownBy(() -> client.getFlows(Languages.ANY)).withCause(connector.failure);
        assertThatIOException()
                .isThrownBy(() -> client.getStructure(STRUCT_REF, Languages.ANY))
                .withCause(connector.failure);
        assertThatIOException()
                .isThrownBy(() -> client.getCodelist(CL_REF1, Languages.ANY))
                .withCause(connector.failure);
        assertThatIOException()
                .isThrownBy(() -> client.getData(ref, STRUCT, Languages.ANY))
                .withCause(connector.failure);
        assertThatIOException()
                .isThrownBy(() -> client.testClient(Languages.ANY))
                .withCause(connector.failure);
    }

    private static final class FakeConnector extends RestSdmx21Client implements HasDetailSupported {
        private SdmxException failure;
        private boolean detailSupported = true;
        private String key;
        private boolean keysOnly;
        private Dataflow flow;
        private DataFlowStructure structure;

        private FakeConnector() throws SdmxException {
            super(ConnectorsRestClient.newProvider(
                    URI.create("https://example.test"), Provider.AuthenticationMethods.NONE, false, false));
        }

        private void checkFailure() throws SdmxException {
            if (failure != null) {
                throw failure;
            }
        }

        @Override
        public Map<String, Dataflow> getDataflows() throws SdmxException {
            checkFailure();
            return Collections.singletonMap("flow", Connectors.fromFlow(FLOW));
        }

        @Override
        public DataFlowStructure getDataFlowStructure(SDMXReference ref, boolean withReferences) throws SdmxException {
            checkFailure();
            assertThat(ref.getId()).isEqualTo(STRUCT_REF.getId());
            assertThat(withReferences).isTrue();
            return Connectors.fromStructure(STRUCT);
        }

        @Override
        public it.bancaditalia.oss.sdmx.api.Codelist getCodes(String id, String agency, String version)
                throws SdmxException {
            checkFailure();
            assertThat(id).isEqualTo(CL_REF1.getId());
            assertThat(agency).isEqualTo(CL_REF1.getAgency());
            assertThat(version).isEqualTo(CL_REF1.getVersion());
            return new it.bancaditalia.oss.sdmx.api.Codelist(
                    new SDMXReference(id, agency, version),
                    CL1.getCodes().entrySet().stream()
                            .collect(Collectors.toMap(Map.Entry::getKey, entry -> new LocalizedText(entry.getValue()))),
                    Collections.emptyMap());
        }

        @Override
        public List<PortableTimeSeries<Double>> getTimeSeries(
                Dataflow flow,
                DataFlowStructure structure,
                String key,
                String start,
                String end,
                boolean keysOnly,
                String updatedAfter,
                boolean includeHistory)
                throws SdmxException {
            checkFailure();
            this.flow = flow;
            this.structure = structure;
            this.key = key;
            this.keysOnly = keysOnly;
            return Collections.emptyList();
        }

        @Override
        public boolean isDetailSupported() {
            return detailSupported;
        }
    }
}
