package sdmxdl.provider.dialects.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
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

public class IneConnectionTest {

    @Test
    public void forwardsLanguageAndQueryToClient() throws IOException {
        Languages languages = Languages.parse("es");
        List<String> calls = new ArrayList<>();
        IneClient client = new IneClient() {
            public @NonNull Marker getMarker() {
                return Marker.parse("test");
            }

            public @NonNull List<Database> getOperations(@NonNull Languages requested) {
                assertThat(requested).isEqualTo(languages);
                calls.add("operations");
                return Collections.singletonList(DATABASE);
            }

            public @NonNull List<Flow> getTables(@NonNull String operation, @NonNull Languages requested) {
                assertThat(operation).isEqualTo(DATABASE.getRef().getId());
                assertThat(requested).isEqualTo(languages);
                calls.add("tables");
                return Collections.singletonList(FLOW);
            }

            public @NonNull DataRepository getTable(@NonNull String tableId, @NonNull Languages requested) {
                assertThat(tableId).isEqualTo(FLOW_REF.getId());
                assertThat(requested).isEqualTo(languages);
                calls.add("table");
                return REPO;
            }

            public @NonNull URI ping(@NonNull Languages requested) {
                assertThat(requested).isEqualTo(languages);
                calls.add("ping");
                return URI.create("https://example.test");
            }
        };
        Query query = Query.builder().key(K1).build();
        try (Connection connection = new IneConnection(client, languages)) {
            assertThat(connection.getDatabases()).containsExactly(DATABASE);
            assertThat(connection.getFlows(DATABASE.getRef())).containsExactly(FLOW);
            assertThat(connection.getMeta(DATABASE.getRef(), FLOW_REF)).isEqualTo(META_SET);
            assertThat(connection.getData(DATABASE.getRef(), FLOW_REF, query).getData())
                    .containsExactly(S1);
            try (Stream<Series> stream = connection.getDataStream(DATABASE.getRef(), FLOW_REF, query)) {
                assertThat(stream.collect(Collectors.toList())).containsExactly(S1);
            }
            assertThat(connection.testConnection()).contains(URI.create("https://example.test"));
            assertThatIOException()
                    .isThrownBy(() -> connection.getFlows(DatabaseRef.NO_DATABASE))
                    .withMessage("A database (operation code) must be specified");
        }
        assertThat(calls).containsExactly("operations", "tables", "tables", "table", "table", "table", "ping");
    }
}
