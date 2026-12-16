package sdmxdl.provider.dialects.drivers;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.provider.dialects.drivers.UisClientImpl.GeoUnit;
import sdmxdl.provider.dialects.drivers.UisClientImpl.Indicator;
import sdmxdl.provider.dialects.drivers.UisClientImpl.IndicatorRecord;

@lombok.experimental.UtilityClass
class UisClientConverter {

    static @NonNull List<Flow> toFlows(@NonNull Indicator[] indicators) {
        return Arrays.stream(indicators).map(UisClientConverter::toFlow).collect(Collectors.toList());
    }

    static @NonNull Flow toFlow(@NonNull Indicator indicator) {
        return Flow.builder()
                .ref(FlowRef.of(AGENCY, indicator.getIndicatorCode(), VERSION))
                .structureRef(STRUCTURE_REF)
                .name(indicator.getName())
                .build();
    }

    static @NonNull Structure toStructure(@NonNull GeoUnit[] geoUnits) {
        LinkedHashMap<String, String> codes = new LinkedHashMap<>();
        for (GeoUnit geoUnit : geoUnits) {
            codes.put(geoUnit.getId(), geoUnit.getName());
        }
        Codelist codelist = Codelist.builder()
                .ref(CodelistRef.of(AGENCY, "CL_GEO_UNIT", VERSION))
                .codes(codes)
                .build();
        return Structure.builder()
                .ref(STRUCTURE_REF)
                .dimension(Dimension.builder()
                        .id(GEO_UNIT_ID)
                        .name("Geographic Unit")
                        .codelist(codelist)
                        .build())
                .attribute(Attribute.builder()
                        .id(MAGNITUDE_ID)
                        .name("Magnitude")
                        .relationship(AttributeRelationship.OBSERVATION)
                        .build())
                .attribute(Attribute.builder()
                        .id(QUALIFIER_ID)
                        .name("Qualifier")
                        .relationship(AttributeRelationship.OBSERVATION)
                        .build())
                .timeDimensionId(TIME_PERIOD_ID)
                .primaryMeasureId(OBS_VALUE_ID)
                .name("UIS Indicator")
                .build();
    }

    static @NonNull DataSet toDataSet(@NonNull FlowRef flowRef, @NonNull List<IndicatorRecord> records) {
        Map<String, Series.Builder> seriesBuilders = new LinkedHashMap<>();
        for (IndicatorRecord record : records) {
            String geoUnit = record.getGeoUnit();
            Series.Builder builder = seriesBuilders.computeIfAbsent(
                    geoUnit, k -> Series.builder().key(Key.of(k)));
            TimeInterval period = toYearlyPeriod(record.getYear());
            double value = record.getValue() != null ? record.getValue() : Double.NaN;
            Obs.Builder obsBuilder = Obs.builder().period(period).value(value);
            if (record.getMagnitude() != null) {
                obsBuilder.meta(MAGNITUDE_ID, record.getMagnitude());
            }
            if (record.getQualifier() != null) {
                obsBuilder.meta(QUALIFIER_ID, record.getQualifier());
            }
            builder.obs(obsBuilder.build());
        }
        return seriesBuilders.values().stream()
                .map(Series.Builder::build)
                .collect(DataSet.toDataSet(flowRef, Query.ALL));
    }

    private static @NonNull TimeInterval toYearlyPeriod(int year) {
        return TimeInterval.of(LocalDateTime.of(year, 1, 1, 0, 0), ANNUAL_DURATION);
    }

    static final String AGENCY = "UIS";
    static final String VERSION = "latest";
    static final StructureRef STRUCTURE_REF = StructureRef.of(AGENCY, "UIS_INDICATOR", VERSION);
    static final String GEO_UNIT_ID = "GEO_UNIT";
    static final String TIME_PERIOD_ID = "TIME_PERIOD";
    static final String OBS_VALUE_ID = "OBS_VALUE";
    static final String MAGNITUDE_ID = "MAGNITUDE";
    static final String QUALIFIER_ID = "QUALIFIER";
    static final sdmxdl.Duration ANNUAL_DURATION = sdmxdl.Duration.parse("P1Y");
}
