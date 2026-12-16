/*
 * Copyright 2015 National Bank of Belgium
 *
 * Licensed under the EUPL, Version 1.1 or - as soon they will be approved
 * by the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 * http://ec.europa.eu/idabc/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */
package sdmxdl.provider.file;

import static org.assertj.core.api.Assertions.assertThat;

import _test.sdmxdl.util.XRepoFileClient;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import tests.sdmxdl.api.ConnectionAssert;
import tests.sdmxdl.api.RepoSamples;

/**
 * @author Philippe Charles
 */
public class FileConnectionTest {

    @Test
    public void testCompliance() throws IOException {
        ConnectionAssert.assertCompliance(
                () -> new FileConnection(new XRepoFileClient(RepoSamples.REPO), RepoSamples.FLOW, Languages.ANY),
                ConnectionAssert.Sample.builder()
                        .validFlow(RepoSamples.FLOW_REF)
                        .invalidFlow(RepoSamples.BAD_FLOW_REF)
                        .validKey(RepoSamples.K1)
                        .invalidKey(RepoSamples.INVALID_KEY)
                        .build());
    }

    @Test
    public void forwardsConnectionLanguages() throws IOException {
        Languages french = Languages.parse("fr");
        List<String> calls = new ArrayList<>();
        FileClient delegate = new XRepoFileClient(RepoSamples.REPO);
        FileClient client = new FileClient() {
            @Override
            public Marker getMarker() {
                return delegate.getMarker();
            }

            @Override
            public @NonNull Optional<URI> testClient(@NonNull Languages languages) throws IOException {
                assertThat(languages).isEqualTo(french);
                calls.add("test");
                return delegate.testClient(languages);
            }

            @Override
            public @NonNull FileInfo decode(@NonNull Languages languages) throws IOException {
                assertThat(languages).isEqualTo(french);
                calls.add("decode");
                return delegate.decode(languages);
            }

            @Override
            public @NonNull Stream<Series> loadData(
                    @NonNull FileInfo info, @NonNull DataRef ref, @NonNull Languages languages) throws IOException {
                assertThat(languages).isEqualTo(french);
                calls.add("data");
                return delegate.loadData(info, ref, languages);
            }
        };
        try (Connection connection = new FileConnection(client, RepoSamples.FLOW, french)) {
            connection.testConnection();
            connection.getMeta(DatabaseRef.NO_DATABASE, RepoSamples.FLOW_REF);
            connection.getData(DatabaseRef.NO_DATABASE, RepoSamples.FLOW_REF, Query.ALL);
        }
        assertThat(calls).containsExactly("test", "decode", "decode", "data");
    }
}
