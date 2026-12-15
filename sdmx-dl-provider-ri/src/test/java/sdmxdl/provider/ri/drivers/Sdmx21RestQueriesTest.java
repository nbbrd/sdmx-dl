/*
 * Copyright 2018 National Bank of Belgium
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
package sdmxdl.provider.ri.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static sdmxdl.Detail.FULL;
import static sdmxdl.Detail.SERIES_KEYS_ONLY;

import java.net.URI;
import nbbrd.io.text.Parser;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.provider.DataRef;

/**
 * @author Philippe Charles
 */
public class Sdmx21RestQueriesTest {

    @Test
    @SuppressWarnings({"null", "ConstantConditions"})
    public void testNPE() {
        for (boolean trailingSlash : new boolean[] {false, true}) {
            Sdmx21RestQueries x = trailingSlash ? Sdmx21RestQueries.WITH_TRAILING_SLASH : Sdmx21RestQueries.DEFAULT;
            assertThatNullPointerException().isThrownBy(() -> x.getFlowsQuery(null));
            assertThatNullPointerException().isThrownBy(() -> x.getStructureQuery(null, specificStruct));
            assertThatNullPointerException().isThrownBy(() -> x.getStructureQuery(base, null));
            assertThatNullPointerException()
                    .isThrownBy(() -> x.getDataQuery(
                            null, DataRef.of(specificFlow, newDataQuery(Key.ALL, SERIES_KEYS_ONLY)), ignoreDsdRef));
            assertThatNullPointerException().isThrownBy(() -> x.getDataQuery(base, null, ignoreDsdRef));
            assertThatNullPointerException()
                    .isThrownBy(() -> x.getDataQuery(
                            base, DataRef.of(specificFlow, newDataQuery(Key.ALL, SERIES_KEYS_ONLY)), null));
        }
    }

    @Test
    public void testGetFlowsQuery() {
        Assertions.assertThat(Sdmx21RestQueries.DEFAULT)
                .satisfies(x -> assertThat(x.getFlowsQuery(base)).hasToString("http://base/dataflow/all/all/latest"));

        Assertions.assertThat(Sdmx21RestQueries.WITH_TRAILING_SLASH.getFlowsQuery(base))
                .hasToString("http://base/dataflow/all/all/latest/");
    }

    @Test
    public void testGetStructureQuery() {
        Assertions.assertThat(Sdmx21RestQueries.DEFAULT).satisfies(x -> {
            assertThat(x.getStructureQuery(base, specificStruct))
                    .hasToString("http://base/datastructure/ECB/EXR/1.0?references=descendants");

            assertThat(x.getStructureQuery(base, genericStruct))
                    .hasToString("http://base/datastructure/all/EXR/latest?references=descendants");
        });

        Assertions.assertThat(Sdmx21RestQueries.WITH_TRAILING_SLASH.getStructureQuery(base, specificStruct))
                .hasToString("http://base/datastructure/ECB/EXR/1.0/?references=descendants");
    }

    @Test
    public void testGetDataQuery() {
        Assertions.assertThat(Sdmx21RestQueries.DEFAULT).satisfies(x -> {
            assertThat(x.getDataQuery(base, DataRef.of(specificFlow, newDataQuery(Key.ALL, FULL)), ignoreDsdRef))
                    .hasToString("http://base/data/ECB%2CEXR%2C1.0/all/all");

            assertThat(x.getDataQuery(
                            base, DataRef.of(specificFlow, newDataQuery(Key.ALL, SERIES_KEYS_ONLY)), ignoreDsdRef))
                    .hasToString("http://base/data/ECB%2CEXR%2C1.0/all/all?detail=serieskeysonly");

            assertThat(x.getDataQuery(
                            base, DataRef.of(genericFlow, newDataQuery(Key.ALL, SERIES_KEYS_ONLY)), ignoreDsdRef))
                    .hasToString("http://base/data/all%2CEXR%2Clatest/all/all?detail=serieskeysonly");

            assertThat(x.getDataQuery(
                            base, DataRef.of(specificFlow, newDataQuery(key, SERIES_KEYS_ONLY)), ignoreDsdRef))
                    .hasToString("http://base/data/ECB%2CEXR%2C1.0/D.NOK.EUR.SP00.A/all?detail=serieskeysonly");

            assertThat(x.getDataQuery(base, DataRef.of(genericFlow, newDataQuery(key, SERIES_KEYS_ONLY)), ignoreDsdRef))
                    .hasToString("http://base/data/all%2CEXR%2Clatest/D.NOK.EUR.SP00.A/all?detail=serieskeysonly");
        });

        Assertions.assertThat(Sdmx21RestQueries.WITH_TRAILING_SLASH.getDataQuery(
                        base, DataRef.of(specificFlow, newDataQuery(Key.ALL, FULL)), ignoreDsdRef))
                .hasToString("http://base/data/ECB%2CEXR%2C1.0/all/all/");
    }

    @Test
    public void testGetDataQueryWithPeriods() {
        Query query = DataRequest.builder()
                .flow(specificFlow)
                .startPeriodOf("2020-06")
                .endPeriodOf("2020")
                .build()
                .toQuery();
        assertThat(Sdmx21RestQueries.DEFAULT.getDataQuery(base, DataRef.of(specificFlow, query), ignoreDsdRef))
                .hasToString("http://base/data/ECB%2CEXR%2C1.0/all/all?startPeriod=2020-06&endPeriod=2020");

        Query exactEnd = Query.builder()
                .endPeriod(java.time.LocalDateTime.of(2020, 3, 1, 0, 0))
                .build();
        assertThat(Sdmx21RestQueries.DEFAULT.getDataQuery(base, DataRef.of(specificFlow, exactEnd), ignoreDsdRef))
                .hasToString("http://base/data/ECB%2CEXR%2C1.0/all/all?endPeriod=2020-03");
    }

    private final URI base = Parser.onURI().parseValue("http://base").orElseThrow(RuntimeException::new);
    private final FlowRef specificFlow = FlowRef.of("ECB", "EXR", "1.0");
    private final FlowRef genericFlow = FlowRef.of(null, "EXR", null);
    private final StructureRef specificStruct = StructureRef.of("ECB", "EXR", "1.0");
    private final StructureRef genericStruct = StructureRef.of(null, "EXR", null);
    private final Key key = Key.parse("D.NOK.EUR.SP00.A");
    private final StructureRef ignoreDsdRef = StructureRef.parse("abc");

    private static Query newDataQuery(Key key, Detail detail) {
        return Query.builder().key(key).detail(detail).build();
    }
}
