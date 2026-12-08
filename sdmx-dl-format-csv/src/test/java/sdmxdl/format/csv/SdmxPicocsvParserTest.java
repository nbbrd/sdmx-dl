package sdmxdl.format.csv;

import static org.assertj.core.api.Assertions.assertThat;
import static tests.sdmxdl.api.RepoSamples.NOT_CODED_ATTRIBUTE;

import java.io.IOException;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import sdmxdl.DataSet;
import sdmxdl.format.ObsParser;
import tests.sdmxdl.api.RepoSamples;

public class SdmxPicocsvParserTest {

    @Test
    public void test() throws IOException {
        DataSet expected = RepoSamples.DATA_SET;

        String csv = SdmxPicocsvFormatter.builder()
                .build()
                .getFormatter(RepoSamples.STRUCT)
                .formatToString(expected);

        DataSet found = SdmxPicocsvParser.builder()
                .factory(ObsParser::newDefault)
                .build()
                .getParser(RepoSamples.STRUCT)
                .parseChars(csv);

        System.out.println(csv);
        System.out.println(found);

        //        assertThat(found).isEqualTo(expected);
    }

    @Test
    public void testFieldLongerThanDefaultLimit() throws IOException {
        String longValue = String.join("", Collections.nCopies(10_000, "x"));
        DataSet expected = DataSet.builder()
                .ref(RepoSamples.FLOW_REF)
                .series(RepoSamples.S1.toBuilder()
                        .meta(NOT_CODED_ATTRIBUTE.getId(), longValue)
                        .build())
                .build();

        String csv = SdmxPicocsvFormatter.builder()
                .build()
                .getFormatter(RepoSamples.STRUCT)
                .formatToString(expected);

        DataSet found = SdmxPicocsvParser.builder()
                .factory(ObsParser::newDefault)
                .build()
                .getParser(RepoSamples.STRUCT)
                .parseChars(csv);

        assertThat(csv).contains(longValue);
        assertThat(found.getData())
                .singleElement()
                .satisfies(series -> assertThat(series.getObs()).hasSize(2));
    }
}
