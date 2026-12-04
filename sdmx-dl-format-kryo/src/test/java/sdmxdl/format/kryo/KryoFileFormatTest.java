package sdmxdl.format.kryo;

import static java.nio.ByteOrder.LITTLE_ENDIAN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static tests.sdmxdl.api.RepoSamples.FLOW_REF;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.time.LocalDateTime;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import sdmxdl.*;

public class KryoFileFormatTest {

    private final KryoFileFormat<DataRepository> x = KryoFileFormat.of(DataRepository.class);

    @Test
    public void testQueryRoundTrip() throws IOException {
        Query query = Query.builder()
                .key(Key.parse("M.BE.INDUSTRY"))
                .detail(Detail.DATA_ONLY)
                .startPeriod(LocalDateTime.of(2010, 1, 1, 0, 0))
                .endPeriod(LocalDateTime.of(2020, 12, 31, 0, 0))
                .firstNObservations(3)
                .lastNObservations(5)
                .build();

        for (Query q : new Query[] {query, Query.ALL}) {
            DataRepository repo = DataRepository.builder()
                    .dataSet(DataSet.builder().ref(FLOW_REF).query(q).build())
                    .build();

            assertThat(x.parseStream(new ByteArrayInputStream(format(repo))))
                    .extracting(o -> o.getDataSets().get(0).getQuery())
                    .isEqualTo(q);
        }
    }

    @Test
    public void testHeader() throws IOException {
        byte[] valid = format(DataRepository.builder().build());

        assertThat(ByteBuffer.wrap(valid).order(LITTLE_ENDIAN).getInt()).isEqualTo(KryoFileFormat.MAGIC);

        byte[] withoutHeader = Arrays.copyOfRange(valid, 8, valid.length);
        assertThatIOException()
                .isThrownBy(() -> x.parseStream(new ByteArrayInputStream(withoutHeader)))
                .withMessageContaining("Invalid header");

        byte[] otherVersion = valid.clone();
        ByteBuffer.wrap(otherVersion).order(LITTLE_ENDIAN).putInt(4, KryoFileFormat.VERSION + 1);
        assertThatIOException()
                .isThrownBy(() -> x.parseStream(new ByteArrayInputStream(otherVersion)))
                .withMessageContaining("Unsupported version");

        assertThatIOException().isThrownBy(() -> x.parseStream(new ByteArrayInputStream(new byte[0])));
    }

    private byte[] format(DataRepository repo) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        x.formatStream(repo, result);
        return result.toByteArray();
    }
}
