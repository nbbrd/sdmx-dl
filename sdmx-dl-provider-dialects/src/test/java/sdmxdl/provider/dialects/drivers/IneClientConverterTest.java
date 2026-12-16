package sdmxdl.provider.dialects.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static sdmxdl.provider.dialects.drivers.IneClientConverter.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import nbbrd.io.text.TextParser;
import org.junit.jupiter.api.Test;
import sdmxdl.*;

public class IneClientConverterTest {

    @Test
    public void testConverterToDatabase() {
        IneClientImpl.Operation op = new IneClientImpl.Operation(25, "30138", "IPC", "Índice de Precios de Consumo");
        Database db = toDatabase(op);
        assertThat(db.getRef()).isEqualTo(DatabaseRef.parse("IPC"));
        assertThat(db.getName()).isEqualTo("Índice de Precios de Consumo");
    }

    @Test
    public void testConverterToFlow() {
        IneClientImpl.Table table =
                new IneClientImpl.Table(50902, "IPC Nacional", null, null, null, null, null, null, null);
        Flow flow = toFlow(table, "IPC");
        assertThat(flow.getRef()).isEqualTo(FlowRef.of("INE", "50902", "1.0"));
        assertThat(flow.getStructureRef()).isEqualTo(StructureRef.of("INE", "DS_50902", "1.0"));
        assertThat(flow.getName()).isEqualTo("IPC Nacional");
        assertThat(flow.getDescription()).isNull();
    }

    @Test
    public void testConverterToFlowDescriptionDistinguishesSameNameFlows() {
        // Real IPS case: two tables share the exact same Nombre but differ by frequency,
        // variant code and publication. The description must make them distinguishable.
        IneClientImpl.Table quarterly = new IneClientImpl.Table(
                28481,
                "Services sector price index by sectors",
                "2015_NAC",
                "Quarterly",
                "Services Sector Price Index",
                "QI",
                "2007",
                "QIV",
                "2023");
        IneClientImpl.Table annual = new IneClientImpl.Table(
                28482,
                "Services sector price index by sectors",
                "2015_NAC_M",
                "Annual",
                "Services Sector Price Index. Annual averages",
                "Y",
                "2007",
                "Y",
                "2023");

        Flow quarterlyFlow = toFlow(quarterly, "IPS");
        Flow annualFlow = toFlow(annual, "IPS");

        assertThat(quarterlyFlow.getName()).isEqualTo(annualFlow.getName());
        assertThat(quarterlyFlow.getDescription())
                .isNotNull()
                .isNotEqualTo(annualFlow.getDescription())
                .contains("Quarterly")
                .contains("2015_NAC")
                .contains("QI 2007\u2013QIV 2023");
        assertThat(annualFlow.getDescription())
                .contains("Annual")
                .contains("2015_NAC_M")
                .contains("Annual averages");
    }

    @Test
    public void testConverterToLangCode() {
        assertThat(toLangCode(Languages.parse("en"))).isEqualTo("EN");
        assertThat(toLangCode(Languages.parse("es"))).isEqualTo("ES");
        assertThat(toLangCode(Languages.ANY)).isEqualTo("EN");
    }

    @Test
    public void testConverterToStructureAndDataSet() throws IOException {
        TextParser<IneClientImpl.SeriesEntry[]> parser =
                TextParser.onParsingReader(IneClientImpl.SeriesEntry::parseAll);

        IneClientImpl.SeriesEntry[] series =
                parser.parseResource(IneClientConverterTest.class, "ine-series.json", StandardCharsets.UTF_8);

        Structure structure = toStructure(series, "50902");
        assertThat(structure.getRef()).isEqualTo(StructureRef.of("INE", "DS_50902", "1.0"));
        assertThat(structure.getDimensions()).isNotEmpty();

        FlowRef flowRef = FlowRef.of("INE", "50902", "1.0");
        DataSet dataSet = buildDataSet(flowRef, series);
        assertThat(dataSet.getRef()).isEqualTo(flowRef);
        assertThat(dataSet.getData()).isNotEmpty();
        dataSet.getData()
                .forEach(s -> assertThat(s.getKey().size())
                        .isEqualTo(structure.getDimensions().size()));
    }

    // Table 76136 mixes national series (variable "Regional totals") with regional series (variable
    // "Autonomous Communities and Cities"). These two geographies are mutually exclusive and occupy
    // the SAME positional slot in the MetaData array, so they must be merged into a single dimension
    // (keyed by position, not by variable name). Each series then has exactly one geography value and
    // a fully specified key.
    @Test
    public void testHeterogeneousSeries() throws IOException {
        TextParser<IneClientImpl.SeriesEntry[]> parser =
                TextParser.onParsingReader(IneClientImpl.SeriesEntry::parseAll);

        IneClientImpl.SeriesEntry[] series = parser.parseResource(
                IneClientConverterTest.class, "ine-series-heterogeneous.json", StandardCharsets.UTF_8);

        Structure structure = toStructure(series, "76136");
        assertThat(structure.getDimensions())
                .describedAs("mutually exclusive geographies share one slot -> 3 positional dimensions")
                .hasSize(3);

        // The shared slot is a single dimension whose name is the union of both variable names and
        // whose codelist holds the values of both geographies; no "_Z" is needed (constant arity).
        Dimension geography = structure.getDimensions().get(1);
        assertThat(geography.getName()).contains("Regional totals").contains("Autonomous Communities and Cities");
        assertThat(geography.getCodes()).containsKeys("16473", "8995");
        assertThat(geography.getCodes()).doesNotContainKey(IneClientConverter.NOT_APPLICABLE_CODE);

        FlowRef flowRef = FlowRef.of("INE", "76136", "1.0");
        DataSet dataSet = buildDataSet(flowRef, series);

        // Every series key is fully specified (no wildcard component).
        dataSet.getData().forEach(s -> {
            assertThat(s.getKey().size()).isEqualTo(3);
            assertThat(s.getKey().isSeries())
                    .describedAs("key '%s' must be fully specified (no wildcard)", s.getKey())
                    .isTrue();
        });

        // Both the national and the regional key resolve to exactly one series.
        assertThat(dataSet.getData(
                                Query.builder().key(Key.parse("74.8995.304092")).build())
                        .getData())
                .hasSize(1);
        assertThat(dataSet.getData(Query.builder()
                                .key(Key.parse("74.16473.304092"))
                                .build())
                        .getData())
                .hasSize(1);
    }

    // INE translates variable labels and renames them over time; the dimension order (and therefore the
    // series keys) must only depend on the language-neutral value Ids.
    @Test
    public void testDimensionOrderIndependentOfLabels() throws IOException {
        TextParser<IneClientImpl.SeriesEntry[]> parser =
                TextParser.onParsingReader(IneClientImpl.SeriesEntry::parseAll);

        String json;
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                IneClientConverterTest.class.getResourceAsStream("ine-series-heterogeneous.json"),
                StandardCharsets.UTF_8))) {
            json = reader.lines().collect(Collectors.joining("\n"));
        }
        String renamed = json.replace("Index and rates", "Índices y Tasas")
                .replace("ECOICOP Groups", "Agrupaciones ECOICOP")
                .replace("Autonomous Communities and Cities", "Comunidades y Ciudades Autónomas")
                .replace("Regional totals", "Totales Territoriales");

        FlowRef flowRef = FlowRef.of("INE", "76136", "1.0");
        assertThat(buildDataSet(flowRef, parser.parseChars(renamed)).getData())
                .extracting(Series::getKey)
                .containsExactlyElementsOf(buildDataSet(flowRef, parser.parseChars(json)).getData().stream()
                        .map(Series::getKey)
                        .collect(Collectors.toList()));
        assertThat(toStructure(parser.parseChars(renamed), "76136").getDimensions())
                .extracting(Dimension::getId)
                .containsExactly(
                        "INDICES_Y_TASAS",
                        "COMUNIDADES_Y_CIUDADES_AUTONOMAS_TOTALES_TERRITORIALES",
                        "AGRUPACIONES_ECOICOP");
    }

    // Table 20252 reuses the SAME variable name ("Type of marriage dissolution") twice in one series
    // for two distinct roles. Identifying dimensions by variable name alone would overwrite one value
    // with the other and collapse distinct series onto the same key; the (variable, occurrence rank)
    // identity keeps them apart.
    @Test
    public void testRepeatedVariableName() throws IOException {
        TextParser<IneClientImpl.SeriesEntry[]> parser =
                TextParser.onParsingReader(IneClientImpl.SeriesEntry::parseAll);

        IneClientImpl.SeriesEntry[] series = parser.parseResource(
                IneClientConverterTest.class, "ine-series-repeated-variable.json", StandardCharsets.UTF_8);

        Structure structure = toStructure(series, "20252");
        assertThat(structure.getDimensions())
                .describedAs("repeated variable name yields two distinct dimensions")
                .hasSize(4);

        FlowRef flowRef = FlowRef.of("INE", "20252", "1.0");
        DataSet dataSet = buildDataSet(flowRef, series);

        // Keys are distinct and fully specified: no collision despite the repeated variable name.
        assertThat(dataSet.getData().stream().map(s -> s.getKey().toString()).distinct())
                .hasSize(2);
        dataSet.getData().forEach(s -> {
            assertThat(s.getKey().size()).isEqualTo(4);
            assertThat(s.getKey().validateOn(structure))
                    .describedAs("key '%s' must validate against the structure", s.getKey())
                    .isNull();
            assertThat(dataSet.getData(Query.builder().key(s.getKey()).build()).getData())
                    .describedAs("key '%s' must round-trip to exactly one series", s.getKey())
                    .hasSize(1);
        });
    }
}
