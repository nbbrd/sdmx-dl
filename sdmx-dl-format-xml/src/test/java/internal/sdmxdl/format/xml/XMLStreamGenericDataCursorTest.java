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
package internal.sdmxdl.format.xml;

import static java.util.Arrays.asList;
import static java.util.stream.Collectors.toMap;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import org.junit.jupiter.api.Test;
import sdmxdl.Attribute;
import sdmxdl.Detail;
import sdmxdl.Key;
import sdmxdl.Languages;
import sdmxdl.Structure;
import sdmxdl.format.DataCursor;
import sdmxdl.format.ObsParser;
import sdmxdl.format.time.GregorianTimePeriod;
import sdmxdl.format.xml.SdmxXmlStreams;
import tests.sdmxdl.api.ByteSource;
import tests.sdmxdl.format.DataCursorAssert;
import tests.sdmxdl.format.xml.SdmxXmlSources;

/**
 * @author Philippe Charles
 */
public class XMLStreamGenericDataCursorTest {

    @Test
    public void testGenericData20() throws Exception {
        ByteSource xml = SdmxXmlSources.NBB_DATA;
        Key.Builder builder = Key.builder(asList("SUBJECT", "LOCATION", "FREQUENCY"));

        DataCursorAssert.assertCompliance(
                () -> {
                    InputStream stream = xml.openStream();
                    ObsParser obsParser = ObsParser.newDefault();
                    try {
                        return XMLStreamGenericDataCursor.sdmx20(
                                xif.createXMLStreamReader(stream), stream, builder, obsParser);
                    } catch (XMLStreamException e) {
                        throw new IOException(e);
                    }
                },
                Key.ALL,
                Detail.FULL);

        ObsParser obsParser = ObsParser.newDefault();
        try (InputStream stream = xml.openStream();
                DataCursor o = XMLStreamGenericDataCursor.sdmx20(
                        xif.createXMLStreamReader(stream), stream, builder, obsParser)) {
            int indexSeries = -1;
            while (o.nextSeries()) {
                switch (++indexSeries) {
                    case 0:
                        assertThat(o.getSeriesKey()).isEqualTo(Key.of("LOCSTL04", "AUS", "M"));
                        assertThat(o.getSeriesAttributes()).hasSize(1).containsEntry("TIME_FORMAT", "P1M");
                        assertThat(o.getSeriesAttribute("TIME_FORMAT")).isEqualTo("P1M");
                        assertThat(o.getSeriesAttribute("hello")).isNull();
                        int indexObs = -1;
                        while (o.nextObs()) {
                            switch (++indexObs) {
                                case 0:
                                    assertThat(o.getObsPeriod())
                                            .isEqualTo(GregorianTimePeriod.YearMonth.parse("1966-02"));
                                    assertThat(o.getObsValue()).isEqualTo(98.68823);
                                    break;
                                case 188:
                                    assertThat(o.getObsPeriod())
                                            .isEqualTo(GregorianTimePeriod.YearMonth.parse("1970-08"));
                                    assertThat(o.getObsValue()).isEqualTo(101.1945);
                                    break;
                                case 199:
                                    assertThat(o.getObsPeriod()).isEqualTo(GregorianTimePeriod.Day.parse("1970-08-17"));
                                    assertThat(o.getObsValue()).isEqualTo(93.7211);
                                    break;
                            }
                        }
                        assertThat(indexObs).isEqualTo(199);
                        break;
                }
            }
            assertThat(indexSeries).isEqualTo(0);
        }
    }

    @Test
    public void testStringPool() throws Exception {
        Structure dsd = SdmxXmlStreams.struct21(Languages.ANY)
                .parseReader(SdmxXmlSources.ECB_DATA_STRUCTURE::openReader)
                .get(0);
        Map<String, String> structureIds =
                dsd.getAttributes().stream().collect(toMap(Attribute::getId, Attribute::getId));

        List<Key> keys = new ArrayList<>();
        List<String> attributeIds = new ArrayList<>();
        try (DataCursor o = SdmxXmlStreams.genericData21(dsd, ObsParser::newDefault)
                .parseReader(SdmxXmlSources.ECB_DATA::openReader)) {
            while (o.nextSeries()) {
                keys.add(o.getSeriesKey());
                attributeIds.addAll(o.getSeriesAttributes().keySet());
            }
        }

        assertThat(attributeIds).isNotEmpty().allSatisfy(id -> assertThat(id).isSameAs(structureIds.get(id)));

        assertThat(keys).hasSizeGreaterThan(1);
        assertThat(keys.get(1).get(0))
                .isEqualTo(keys.get(0).get(0))
                .isSameAs(keys.get(0).get(0));
    }

    @Test
    public void testGenericData21() throws Exception {
        ByteSource xml = SdmxXmlSources.OTHER_GENERIC21;
        Key.Builder builder = Key.builder(asList(
                "FREQ",
                "AME_REF_AREA",
                "AME_TRANSFORMATION",
                "AME_AGG_METHOD",
                "AME_UNIT",
                "AME_REFERENCE",
                "AME_ITEM"));

        DataCursorAssert.assertCompliance(
                () -> {
                    InputStream stream = xml.openStream();
                    ObsParser obsParser = ObsParser.newDefault();
                    try {
                        return XMLStreamGenericDataCursor.sdmx21(
                                xif.createXMLStreamReader(stream), stream, builder, obsParser);
                    } catch (XMLStreamException e) {
                        throw new IOException(e);
                    }
                },
                Key.ALL,
                Detail.FULL);

        ObsParser obsParser = ObsParser.newDefault();
        try (InputStream stream = xml.openStream();
                DataCursor o = XMLStreamGenericDataCursor.sdmx21(
                        xif.createXMLStreamReader(stream), stream, builder, obsParser)) {
            assertThat(o.nextSeries()).isTrue();
            assertThat(o.getSeriesKey()).isEqualTo(Key.of("A", "BEL", "1", "0", "0", "0", "OVGD"));
            assertThat(o.getSeriesAttributes())
                    .hasSize(3)
                    .containsEntry("EXT_TITLE", "Belgium - Gross domestic product at 2010 market prices")
                    .containsEntry(
                            "TITLE_COMPL",
                            "Belgium - Gross domestic product at 2010 market prices - Mrd EURO-BEF - AMECO data class: Data at constant prices")
                    .containsEntry("EXT_UNIT", "Mrd EURO-BEF");
            assertThat(o.getSeriesAttribute("EXT_UNIT")).isEqualTo("Mrd EURO-BEF");
            assertThat(o.getSeriesAttribute("hello")).isNull();
            int indexObs = -1;
            while (o.nextObs()) {
                switch (++indexObs) {
                    case 0:
                        assertThat(o.getObsPeriod()).isEqualTo(GregorianTimePeriod.Year.parse("1960"));
                        assertThat(o.getObsValue()).isEqualTo(92.0142);
                        break;
                    case 56:
                        assertThat(o.getObsPeriod()).isEqualTo(GregorianTimePeriod.Year.parse("2016"));
                        assertThat(o.getObsValue()).isEqualTo(386.5655);
                        break;
                }
            }
            assertThat(indexObs).isEqualTo(56);
            assertThat(o.nextSeries()).isFalse();
        }
    }

    @Test
    public void testGenericData21Bis() throws Exception {
        ByteSource xml = SdmxXmlSources.ECB_DATA;
        Key.Builder builder = Key.builder(asList(
                "FREQ",
                "AME_REF_AREA",
                "AME_TRANSFORMATION",
                "AME_AGG_METHOD",
                "AME_UNIT",
                "AME_REFERENCE",
                "AME_ITEM"));

        DataCursorAssert.assertCompliance(
                () -> {
                    InputStream stream = xml.openStream();
                    ObsParser obsParser = ObsParser.newDefault();
                    try {
                        return XMLStreamGenericDataCursor.sdmx21(
                                xif.createXMLStreamReader(stream), stream, builder, obsParser);
                    } catch (XMLStreamException e) {
                        throw new IOException(e);
                    }
                },
                Key.ALL,
                Detail.FULL);

        ObsParser obsParser = ObsParser.newDefault();
        try (InputStream stream = xml.openStream();
                DataCursor o = XMLStreamGenericDataCursor.sdmx21(
                        xif.createXMLStreamReader(stream), stream, builder, obsParser)) {
            int indexSeries = -1;
            while (o.nextSeries()) {
                switch (++indexSeries) {
                    case 0:
                        assertThat(o.getSeriesKey()).isEqualTo(Key.of("A", "DEU", "1", "0", "319", "0", "UBLGE"));
                        int indexObs = -1;
                        while (o.nextObs()) {
                            switch (++indexObs) {
                                case 0:
                                    assertThat(o.getObsPeriod()).isEqualTo(GregorianTimePeriod.Year.parse("1991"));
                                    assertThat(o.getObsValue()).isEqualTo(-2.8574221);
                                    break;
                                case 24:
                                    assertThat(o.getObsPeriod()).isEqualTo(GregorianTimePeriod.Year.parse("2015"));
                                    assertThat(o.getObsValue()).isEqualTo(-0.1420473);
                                    break;
                            }
                        }
                        assertThat(indexObs).isEqualTo(24);
                        break;
                    case 119:
                        assertThat(o.getSeriesKey()).isEqualTo(Key.of("A", "HRV", "1", "0", "0", "0", "ZUTN"));
                        assertThat(o.nextObs()).isFalse();
                        break;
                }
            }
            assertThat(indexSeries).isEqualTo(119);
        }
    }

    private final XMLInputFactory xif = ImmutableXMLInputFactory.getInputFactoryWithoutNamespace();
}
