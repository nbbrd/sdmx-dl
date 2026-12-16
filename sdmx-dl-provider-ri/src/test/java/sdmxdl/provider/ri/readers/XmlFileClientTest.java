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
package sdmxdl.provider.ri.readers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static sdmxdl.Languages.ANY;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import nbbrd.io.net.MediaType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sdmxdl.*;
import sdmxdl.file.FileSource;
import sdmxdl.format.xml.XmlMediaTypes;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.file.FileClient;
import sdmxdl.provider.file.FileConnection;
import sdmxdl.provider.file.FileInfo;
import tests.sdmxdl.api.ConnectionAssert;
import tests.sdmxdl.api.RepoSamples;
import tests.sdmxdl.format.xml.SdmxXmlSources;

/**
 * @author Philippe Charles
 */
public class XmlFileClientTest {

    @Test
    public void testCompactData21(@TempDir Path temp) throws IOException {
        File compact21 = temp.resolve("compact21").toFile();
        SdmxXmlSources.OTHER_COMPACT21.copyTo(compact21);

        FileSource source = sourceOf(compact21);
        FileClient x = new XmlFileClient(source, DECODER, null, null);

        FileInfo info = x.decode(ANY);

        assertThat(info.getDataType()).isEqualTo(XmlMediaTypes.STRUCTURE_SPECIFIC_DATA_21);
        assertThat(info.getStructure().getDimensions()).hasSize(7);

        Key key = Key.of("A", "BEL", "1", "0", "0", "0", "OVGD");

        try (Stream<Series> o = x.loadData(info, DataRef.of(source.asDataflowRef(), Query.ALL), ANY)) {
            assertThat(o).singleElement().satisfies(series -> {
                assertThat(series.getKey()).isEqualTo(key);
                //                        assertThat(series.getFreq()).isEqualTo(Frequency.ANNUAL);
                assertThat(series.getObs()).hasSize(57).element(0).satisfies(obs -> {
                    assertThat(obs.getPeriod()).hasToString("1960-01-01T00:00:00/P1Y");
                    assertThat(obs.getValue()).isEqualTo(92.0142);
                });
                assertThat(series.getObs()).element(56).satisfies(obs -> {
                    assertThat(obs.getPeriod()).hasToString("2016-01-01T00:00:00/P1Y");
                    assertThat(obs.getValue()).isEqualTo(386.5655);
                });
            });
        }

        Query recent = Query.builder()
                .key(key)
                .startPeriod(LocalDateTime.of(2010, 1, 1, 0, 0))
                .build();
        try (Stream<Series> data = x.loadData(info, DataRef.of(source.asDataflowRef(), recent), ANY)) {
            assertThat(data).singleElement().satisfies(series -> {
                assertThat(series.getObs()).hasSize(7);
                assertThat(series.getObs().first().getPeriod().getStart())
                        .isEqualTo(LocalDateTime.of(2010, 1, 1, 0, 0));
            });
        }
        Query missing = Query.builder()
                .key(Key.of("Q", "BEL", "1", "0", "0", "0", "OVGD"))
                .build();
        try (Stream<Series> data = x.loadData(info, DataRef.of(source.asDataflowRef(), missing), ANY)) {
            assertThat(data).isEmpty();
        }
        FileInfo unsupported = FileInfo.of(MediaType.parse("application/json"), info.getStructure());
        assertThatIOException()
                .isThrownBy(() -> x.loadData(unsupported, DataRef.of(source.asDataflowRef(), Query.ALL), ANY))
                .withMessageContaining("application/json");

        ConnectionAssert.assertCompliance(
                () -> new FileConnection(x, FLOW, ANY),
                ConnectionAssert.Sample.builder()
                        .validFlow(source.asDataflowRef())
                        .invalidFlow(RepoSamples.BAD_FLOW_REF)
                        .validKey(key)
                        .invalidKey(Key.of("zzz"))
                        .build());
    }

    @Test
    public void testTestClient(@TempDir Path temp) throws IOException {
        File compact21 = temp.resolve("compact21").toFile();
        SdmxXmlSources.OTHER_COMPACT21.copyTo(compact21);

        assertThat(clientOf(compact21).testClient(ANY))
                .hasValue(compact21.toURI())
                .map(URI::toString)
                .hasValue(temp.resolve("compact21").toUri().toString());

        File missing = Files.createTempFile("missing", ".xml").toFile();
        assertThat(missing.delete()).isTrue();

        assertThatIOException()
                .isThrownBy(() -> clientOf(missing).testClient(ANY))
                .isInstanceOf(FileNotFoundException.class);

        FileSource missingStructure = FileSource.builder()
                .data(compact21)
                .structure(temp.resolve("missing-structure.xml").toFile())
                .build();
        assertThatIOException()
                .isThrownBy(() -> new XmlFileClient(missingStructure, DECODER, null, null).testClient(ANY))
                .isInstanceOf(FileNotFoundException.class);
        Files.createFile(missingStructure.getStructure().toPath());
        assertThat(new XmlFileClient(missingStructure, DECODER, null, null).testClient(ANY))
                .hasValue(compact21.toURI());
    }

    @Test
    public void decodeUsesEachRequestLanguage(@TempDir Path temp) throws IOException {
        FileSource source = sourceOf(temp.resolve("data.xml").toFile());
        Decoder decoder = (file, languages) -> {
            assertThat(file).isEqualTo(source);
            return FileInfo.of(
                    XmlMediaTypes.STRUCTURE_SPECIFIC_DATA_21,
                    RepoSamples.STRUCT.toBuilder().name(languages.toString()).build());
        };
        XmlFileClient client = new XmlFileClient(source, decoder, null, null);
        assertThat(client.decode(Languages.parse("fr")).getStructure().getName())
                .isEqualTo("fr");
        assertThat(client.decode(Languages.parse("en")).getStructure().getName())
                .isEqualTo("en");
    }

    private static XmlFileClient clientOf(File file) {
        return new XmlFileClient(sourceOf(file), DECODER, null, null);
    }

    public static FileSource sourceOf(File compact21) {
        return FileSource.builder().data(compact21).build();
    }

    public static final Decoder DECODER = new XmlDecoder(null);
    public static final Flow FLOW = Flow.builder()
            .ref(FlowRef.parse("data"))
            .structureRef(StructureRef.parse("xyz"))
            .name("label")
            .build();
}
