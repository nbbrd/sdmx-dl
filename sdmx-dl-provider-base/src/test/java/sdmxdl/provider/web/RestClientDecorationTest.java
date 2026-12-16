package sdmxdl.provider.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static tests.sdmxdl.api.RepoSamples.FLOW_REF;
import static tests.sdmxdl.api.RepoSamples.REPO;

import _test.sdmxdl.util.XRepoRestClient;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import nbbrd.io.text.BaseProperty;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.Connection;
import sdmxdl.DataRepository;
import sdmxdl.DatabaseRef;
import sdmxdl.EventListener;
import sdmxdl.Languages;
import sdmxdl.Query;
import sdmxdl.Series;
import sdmxdl.TooManySeriesException;
import sdmxdl.provider.DataRef;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;
import tests.sdmxdl.api.RepoSamples;

public class RestClientDecorationTest {

    @Test
    public void testMaxSeriesDecorationUsesSourceProperty() throws IOException {
        WebSource source = RepoSamples.BASIC_SOURCE.toBuilder()
                .propertyOf(DriverProperties.MAX_SERIES_PROPERTY.getKey(), 1)
                .build();
        RestClient client = new MaxSeriesRestClientDecoration()
                .decorate(XRepoRestClient.of(REPO), source, WebContext.builder().build());

        try (Connection connection = RestConnection.of(client, Languages.ANY)) {
            assertThatIOException()
                    .isThrownBy(() -> connection.getData(DatabaseRef.NO_DATABASE, FLOW_REF, Query.ALL))
                    .isInstanceOf(TooManySeriesException.class);
        }
    }

    @Test
    public void testEventDecorationUsesContextListener() throws IOException {
        List<String> events = new ArrayList<>();
        EventListener listener = (marker, message) -> events.add(marker + ":" + message);
        WebContext context = WebContext.builder().onEvent(source -> listener).build();

        RestClient client =
                new EventRestClientDecoration().decorate(XRepoRestClient.of(REPO), RepoSamples.BASIC_SOURCE, context);

        client.getFlows(Languages.ANY);

        assertThat(events).anySatisfy(event -> assertThat(event).startsWith("QUERY:"));
    }

    @Test
    public void eventDecoratorReportsQueriesAndConsumedDataOnClose() throws IOException {
        List<String> events = new ArrayList<>();
        RestClient client = new EventRestClientDecorator(
                XRepoRestClient.of(REPO), (marker, message) -> events.add(marker + ":" + message));
        DataRef ref = DataRef.of(FLOW_REF, Query.ALL);
        client.getFlows(Languages.ANY);
        client.getStructure(RepoSamples.STRUCT_REF, Languages.ANY);
        try (java.util.stream.Stream<Series> data = client.getData(ref, RepoSamples.STRUCT, Languages.ANY)) {
            Series first = data.findFirst().orElseThrow(AssertionError::new);
            assertThat(events).hasSize(5);
            data.close();
            assertThat(events.get(5))
                    .startsWith("QUERY:Received 1 series, " + first.getObs().size() + " observations (");
        }
        assertThat(events).hasSize(6);
        assertThat(events.get(0)).isEqualTo("QUERY:Querying flows");
        assertThat(events.get(1)).startsWith("QUERY:Got " + REPO.getFlows().size() + " flows (");
        assertThat(events.get(2)).startsWith("QUERY:Querying structure");
        assertThat(events.get(3)).startsWith("QUERY:Got structure with ");
        assertThat(events.get(4)).startsWith("QUERY:Querying data");
    }

    @Test
    public void testConnectionFactoryExposesDecorationProperties() {
        RestClientFactory supplier = new RestClientFactory() {
            @Override
            public @NonNull List<BaseProperty> getClientProperties() {
                return Collections.emptyList();
            }

            @Override
            public @NonNull RestClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
                return XRepoRestClient.of(DataRepository.builder().build());
            }
        };

        assertThat(RestConnectionFactory.builder()
                        .factory(supplier)
                        .decoration(new MaxSeriesRestClientDecoration())
                        .build()
                        .getConnectionProperties())
                .contains(DriverProperties.MAX_SERIES_PROPERTY);
    }
}
