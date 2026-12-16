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

public class UisConnectionTest {

    @Test
    public void forwardsLanguageAndQueryToClient() throws IOException {
        Languages languages = Languages.parse("fr");
        List<String> calls = new ArrayList<>();
        UisClient client = new UisClient() {
            public @NonNull Marker getMarker() {
                return Marker.parse("test");
            }

            public @NonNull List<Flow> getIndicators(@NonNull Languages requested) {
                assertThat(requested).isEqualTo(languages);
                calls.add("indicators");
                return Collections.singletonList(FLOW);
            }

            public @NonNull Structure getStructure(@NonNull Languages requested) {
                assertThat(requested).isEqualTo(languages);
                calls.add("structure");
                return STRUCT;
            }

            public @NonNull DataSet getData(@NonNull String indicator, @NonNull Languages requested) {
                assertThat(indicator).isEqualTo(FLOW_REF.getId());
                assertThat(requested).isEqualTo(languages);
                calls.add("data");
                return DATA_SET;
            }

            public @NonNull URI ping(@NonNull Languages requested) {
                assertThat(requested).isEqualTo(languages);
                calls.add("ping");
                return URI.create("https://example.test");
            }
        };
        Query query = Query.builder().key(K1).build();
        try (Connection connection = new UisConnection(client, languages)) {
            assertThat(connection.getDatabases()).isEmpty();
            assertThat(connection.getFlows(DatabaseRef.NO_DATABASE)).containsExactly(FLOW);
            assertThat(connection.getMeta(DatabaseRef.NO_DATABASE, FLOW_REF)).isEqualTo(META_SET);
            assertThat(connection
                            .getData(DatabaseRef.NO_DATABASE, FLOW_REF, query)
                            .getData())
                    .containsExactly(S1);
            try (Stream<Series> stream = connection.getDataStream(DatabaseRef.NO_DATABASE, FLOW_REF, query)) {
                assertThat(stream.collect(Collectors.toList())).containsExactly(S1);
            }
            assertThat(connection.testConnection()).contains(URI.create("https://example.test"));
        }
        assertThat(calls).containsExactly("indicators", "indicators", "structure", "data", "data", "ping");
    }
}
