package sdmxdl.provider.dialects.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static tests.sdmxdl.api.RepoSamples.*;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.provider.Marker;

public class StatCanConnectionTest {

    @Test
    public void forwardsLanguageAndQueryToClient() throws IOException {
        Languages languages = Languages.parse("fr");
        FlowRef ref = StatCanClientConverter.toDataflowRef(1234);
        StructureRef structureRef = StatCanClientConverter.toDataStructureRef(1234);
        Flow flow = FLOW.toBuilder().ref(ref).structureRef(structureRef).build();
        Structure structure = STRUCT.toBuilder().ref(structureRef).build();
        DataRepository repository = DataRepository.builder()
                .structure(structure)
                .dataSet(DATA_SET.toBuilder().ref(ref).build())
                .build();
        List<String> calls = new ArrayList<>();
        StatCanClient client = new StatCanClient() {
            public @NonNull Marker getMarker() {
                return Marker.parse("test");
            }

            public @NonNull List<Flow> getFlows(@NonNull Languages requested) {
                assertThat(requested).isEqualTo(languages);
                calls.add("flows");
                return Collections.singletonList(flow);
            }

            public @NonNull DataRepository getStructAndData(int productId, @NonNull Languages requested) {
                assertThat(productId).isEqualTo(1234);
                assertThat(requested).isEqualTo(languages);
                calls.add("table");
                return repository;
            }

            public @NonNull URI ping(@NonNull Languages requested) {
                assertThat(requested).isEqualTo(languages);
                calls.add("ping");
                return URI.create("https://example.test");
            }
        };
        Query query = Query.builder().key(K1).build();
        try (Connection connection = new StatCanConnection(client, languages)) {
            assertThat(connection.getDatabases()).isEmpty();
            assertThat(connection.getFlows(DatabaseRef.NO_DATABASE)).containsExactly(flow);
            assertThat(connection.getMeta(DatabaseRef.NO_DATABASE, ref))
                    .isEqualTo(MetaSet.builder().flow(flow).structure(structure).build());
            assertThat(connection.getData(DatabaseRef.NO_DATABASE, ref, query).getData())
                    .containsExactly(S1);
            try (Stream<Series> stream = connection.getDataStream(DatabaseRef.NO_DATABASE, ref, query)) {
                assertThat(stream.collect(Collectors.toList())).containsExactly(S1);
            }
            assertThat(connection.testConnection()).contains(URI.create("https://example.test"));
        }
        assertThat(calls).containsExactly("flows", "flows", "table", "flows", "table", "flows", "table", "ping");
    }
}
