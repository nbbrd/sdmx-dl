package sdmxdl.provider.dialects.drivers;

import static java.util.Collections.singletonMap;
import static org.assertj.core.api.Assertions.*;
import static sdmxdl.provider.dialects.drivers.UisClientConverter.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.provider.dialects.drivers.UisClientImpl.GeoUnit;
import sdmxdl.provider.dialects.drivers.UisClientImpl.Indicator;
import sdmxdl.provider.dialects.drivers.UisClientImpl.IndicatorDataResponse;

public class UisClientConverterTest {

    @Test
    public void testFlows() throws IOException {
        List<Flow> flows;
        try (Reader reader = open("uis-indicators.json")) {
            flows = UisClientConverter.toFlows(Indicator.parseAll(reader));
        }
        assertThat(flows)
                .extracting(Flow::getRef, Flow::getStructureRef, Flow::getName)
                .containsExactly(
                        tuple(
                                FlowRef.of(AGENCY, "20222", VERSION),
                                STRUCTURE_REF,
                                "Technicians (FTE) - Not specified sectors"),
                        tuple(
                                FlowRef.of(AGENCY, "CR.1", VERSION),
                                STRUCTURE_REF,
                                "Completion rate, primary education, both sexes (%)"));
    }

    @Test
    public void testStructure() throws IOException {
        Structure structure;
        try (Reader reader = open("uis-geounits.json")) {
            structure = UisClientConverter.toStructure(GeoUnit.parseAll(reader));
        }
        assertThat(structure.getDimensions()).singleElement().satisfies(dimension -> {
            assertThat(dimension.getId()).isEqualTo(GEO_UNIT_ID);
            assertThat(dimension.getCodelist().getCodes())
                    .containsExactly(
                            entry("BEL", "Belgium"),
                            entry("FRA", "France"),
                            entry("GPE: Low income WB FY27, August 2026", "Low income WB FY27, August 2026"));
        });
        assertThat(structure.getAttributes()).extracting(Attribute::getId).containsExactly(MAGNITUDE_ID, QUALIFIER_ID);
        assertThat(structure.getTimeDimensionId()).isEqualTo(TIME_PERIOD_ID);
    }

    @Test
    public void testData() throws IOException {
        FlowRef ref = FlowRef.of(AGENCY, "CR.1", VERSION);
        DataSet dataSet;
        try (Reader reader = open("uis-data.json")) {
            dataSet = UisClientConverter.toDataSet(
                    ref, IndicatorDataResponse.parse(reader).getRecordsOrThrow("CR.1"));
        }
        assertThat(dataSet.getData()).extracting(Series::getKey).containsExactly(Key.of("FRA"), Key.of("JAM"));
        assertThat(dataSet.getData())
                .element(1)
                .satisfies(series -> assertThat(series.getObs())
                        .extracting(Obs::getValue, Obs::getMeta)
                        .containsExactly(
                                tuple(0.0, singletonMap(MAGNITUDE_ID, "LOWREL")),
                                tuple(Double.NaN, singletonMap(QUALIFIER_ID, "UIS_EST"))));
    }

    @Test
    public void testDataHint() throws IOException {
        IndicatorDataResponse response;
        try (Reader reader = open("uis-data-hint.json")) {
            response = IndicatorDataResponse.parse(reader);
        }
        assertThatIOException()
                .isThrownBy(() -> response.getRecordsOrThrow("NOPE_XYZ"))
                .withMessage("UIS provides no data for indicator 'NOPE_XYZ': "
                        + "UIS::HINT::001: The indicator could not be found, NOPE_XYZ");
    }

    private static Reader open(String resource) {
        return new InputStreamReader(
                UisClientConverterTest.class.getResourceAsStream(resource), StandardCharsets.UTF_8);
    }
}
