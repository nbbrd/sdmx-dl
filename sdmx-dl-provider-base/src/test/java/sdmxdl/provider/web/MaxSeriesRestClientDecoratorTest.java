package sdmxdl.provider.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static tests.sdmxdl.api.RepoSamples.*;

import _test.sdmxdl.util.XRepoRestClient;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.provider.caching.MemCache;

public class MaxSeriesRestClientDecoratorTest {

    @Test
    public void testGetData() throws IOException {
        int total = DATA_SET.getData().size();

        assertThat(getDataSet(total, Detail.FULL).getData()).hasSize(total);

        for (Detail detail : Detail.values()) {
            assertThatIOException()
                    .isThrownBy(() -> getDataSet(total - 1, detail))
                    .isInstanceOf(TooManySeriesException.class)
                    .withMessageContaining(DriverProperties.MAX_SERIES_PROPERTY.getKey())
                    .satisfies(ex ->
                            assertThat(((TooManySeriesException) ex).getLimit()).isEqualTo(total - 1));
        }
    }

    private static DataSet getDataSet(long maxSeries, Detail detail) throws IOException {
        RestClient limited = new MaxSeriesRestClientDecorator(XRepoRestClient.of(REPO), maxSeries);
        RestClient cached = new CachedRestClientDecorator(
                limited,
                MemCache.<DataRepository>builder().build(),
                URI.create("cache:rest"),
                Duration.ofHours(1),
                Duration.ZERO);
        try (Connection connection = RestConnection.of(cached)) {
            return connection.getData(
                    DatabaseRef.NO_DATABASE,
                    FLOW_REF,
                    Query.builder().detail(detail).build());
        }
    }
}
