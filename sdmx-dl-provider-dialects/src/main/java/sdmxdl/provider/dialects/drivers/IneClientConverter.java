package sdmxdl.provider.dialects.drivers;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import lombok.NonNull;
import sdmxdl.*;

@lombok.experimental.UtilityClass
class IneClientConverter {

    static final String AGENCY = "INE";
    static final String VERSION = "1.0";

    static @NonNull String toLangCode(@NonNull Languages languages) {
        return "es".equals(languages.lookupTag(Arrays.asList("en", "es"))) ? "ES" : "EN";
    }

    static @NonNull List<Database> toOperationList(@NonNull IneClientImpl.Operation[] operations) {
        return Arrays.stream(operations).map(IneClientConverter::toDatabase).collect(Collectors.toList());
    }

    static @NonNull Database toDatabase(@NonNull IneClientImpl.Operation op) {
        return new Database(DatabaseRef.parse(op.getCodigo()), op.getNombre());
    }

    static @NonNull List<Flow> toTableList(@NonNull IneClientImpl.Table[] tables, @NonNull String opCode) {
        return Arrays.stream(tables).map(table -> toFlow(table, opCode)).collect(Collectors.toList());
    }

    @SuppressWarnings("unused")
    static @NonNull Flow toFlow(@NonNull IneClientImpl.Table table, @NonNull String opCode) {
        String tableId = String.valueOf(table.getId());
        FlowRef flowRef = FlowRef.of(AGENCY, tableId, VERSION);
        StructureRef structRef = toStructureRef(tableId);
        Flow.Builder builder =
                Flow.builder().ref(flowRef).structureRef(structRef).name(table.getNombre());
        String description = toFlowDescription(table);
        if (description != null) {
            builder.description(description);
        }
        return builder.build();
    }

    // Many INE tables share the same Nombre (e.g. all 9 IPS tables are "Services sector
    // price index by sectors"), so the name alone cannot tell flows apart. Surface the
    // distinguishing metadata (frequency, variant code, covered period) in the description.
    // Note: a few tables remain indistinguishable even here (same name, code and period);
    // only the FlowRef id and their actual content separate those.
    @org.jspecify.annotations.Nullable static String toFlowDescription(@NonNull IneClientImpl.Table table) {
        List<String> parts = new ArrayList<>();
        if (table.getPeriodicidad() != null) {
            parts.add(table.getPeriodicidad());
        }
        if (table.getCodigo() != null) {
            parts.add(table.getCodigo());
        }
        String period = toPeriodRange(table);
        if (period != null) {
            parts.add(period);
        }
        String publication = table.getPublicacion();
        if (publication != null && !publication.equals(table.getNombre())) {
            parts.add(publication);
        }
        return parts.isEmpty() ? null : String.join(" \u00b7 ", parts);
    }

    @org.jspecify.annotations.Nullable private static String toPeriodRange(@NonNull IneClientImpl.Table table) {
        String start = joinPeriod(table.getPeriodoIni(), table.getAnyoIni());
        String end = joinPeriod(table.getPeriodoFin(), table.getAnyoFin());
        if (start == null && end == null) {
            return null;
        }
        if (end == null || end.equals(start)) {
            return start;
        }
        if (start == null) {
            return end;
        }
        return start + "\u2013" + end;
    }

    @org.jspecify.annotations.Nullable private static String joinPeriod(
            @org.jspecify.annotations.Nullable String period, @org.jspecify.annotations.Nullable String year) {
        if (year == null) {
            return period;
        }
        return period == null ? year : period + " " + year;
    }

    static @NonNull StructureRef toStructureRef(@NonNull String tableId) {
        return StructureRef.of(AGENCY, "DS_" + tableId, VERSION);
    }

    static @NonNull String flowRefToTableId(@NonNull FlowRef flowRef) {
        return flowRef.getId();
    }

    static @NonNull Structure toStructure(@NonNull IneClientImpl.SeriesEntry[] series, @NonNull String tableId) {
        // Dimensions are built from a co-occurrence analysis of the variables (see groupVariables):
        // each dimension is a set of variables that never appear together and therefore represent
        // alternative breakdowns of one concept (e.g. "Districts / Municipalities / Sections", or
        // "Countries and Continents / Geographical Areas of the Rest of the World"). This is robust
        // to three INE quirks that break simpler approaches: (a) grouping by variable name alone
        // over-splits a table into a DSD where no real key exists; (b) grouping by MetaData position
        // is wrong because INE does NOT return MetaData in a consistent order across series; (c) the
        // same variable name can appear several times in one series, so identity must include an
        // occurrence rank.
        List<VarGroup> groups = groupVariables(series);

        Structure.Builder builder = Structure.builder()
                .ref(toStructureRef(tableId))
                .timeDimensionId(TIME_PERIOD_ID)
                .primaryMeasureId(OBS_VALUE_ID)
                .name(tableId);

        Set<String> usedIds = new HashSet<>();
        for (VarGroup group : groups) {
            String dimId = uniqueDimensionId(usedIds, group.getName());
            LinkedHashMap<String, String> codes = group.getCodes();
            if (group.isPartial()) {
                // A series that carries no variable of this dimension is keyed with an explicit
                // "not applicable" code (see toKey), which must exist in the codelist.
                codes.put(NOT_APPLICABLE_CODE, NOT_APPLICABLE_LABEL);
            }
            Codelist codelist = Codelist.builder()
                    .ref(CodelistRef.of(AGENCY, "CL_" + dimId, VERSION))
                    .codes(codes)
                    .build();
            builder.dimension(Dimension.builder()
                    .id(dimId)
                    .name(group.getName())
                    .codelist(codelist)
                    .build());
        }

        return builder.build();
    }

    // Partitions the table's "items" into dimensions using their co-occurrence signature: the set of
    // other items an item ever shares a series with. An item is a (variable name, occurrence rank)
    // pair, so a variable reused several times in one series contributes several items. Two items
    // with the same signature provably never co-occur (an item is never in its own signature), so
    // they are alternative breakdowns of a single dimension and are merged; their codelist is the
    // union of their value Ids (Id is used because the value Codigo collides across variables, e.g.
    // "00"). Dimensions are ordered by their value Ids rather than by name: labels are translated and
    // INE renames variables over time, which would otherwise reorder the dimensions and change the
    // series keys.
    private static List<VarGroup> groupVariables(IneClientImpl.SeriesEntry[] series) {
        Map<String, Set<String>> coOccurrence = new LinkedHashMap<>();
        for (IneClientImpl.SeriesEntry entry : series) {
            List<String> items = itemsOf(entry);
            for (String item : items) {
                coOccurrence.computeIfAbsent(item, k -> new HashSet<>());
            }
            for (String a : items) {
                for (String b : items) {
                    if (!a.equals(b)) {
                        coOccurrence.get(a).add(b);
                    }
                }
            }
        }

        Map<Set<String>, Set<String>> bySignature = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> e : coOccurrence.entrySet()) {
            bySignature.computeIfAbsent(e.getValue(), k -> new TreeSet<>()).add(e.getKey());
        }

        List<Set<String>> groupItems = new ArrayList<>(bySignature.values());

        int groupCount = groupItems.size();
        Map<String, Integer> itemToGroup = new HashMap<>();
        List<LinkedHashMap<String, String>> codes = new ArrayList<>();
        for (int i = 0; i < groupCount; i++) {
            codes.add(new LinkedHashMap<>());
            for (String item : groupItems.get(i)) {
                itemToGroup.put(item, i);
            }
        }

        int[] seriesWithGroup = new int[groupCount];
        for (IneClientImpl.SeriesEntry entry : series) {
            List<String> items = itemsOf(entry);
            List<IneClientImpl.MetaValue> meta = entry.getMetaData();
            boolean[] present = new boolean[groupCount];
            for (int k = 0; k < items.size(); k++) {
                int gi = itemToGroup.get(items.get(k));
                codes.get(gi)
                        .put(String.valueOf(meta.get(k).getId()), meta.get(k).getNombre());
                present[gi] = true;
            }
            for (int i = 0; i < groupCount; i++) {
                if (present[i]) seriesWithGroup[i]++;
            }
        }

        List<VarGroup> result = new ArrayList<>();
        for (int i = 0; i < groupCount; i++) {
            boolean partial = seriesWithGroup[i] < series.length;
            result.add(new VarGroup(groupDisplayName(groupItems.get(i)), groupItems.get(i), codes.get(i), partial));
        }
        result.sort(Comparator.comparing(IneClientConverter::sortedValueIds, IneClientConverter::compareValueIds)
                .thenComparing(VarGroup::getName));
        return result;
    }

    private static long[] sortedValueIds(VarGroup group) {
        return group.getCodes().keySet().stream()
                .mapToLong(Long::parseLong)
                .sorted()
                .toArray();
    }

    private static int compareValueIds(long[] left, long[] right) {
        for (int i = 0; i < Math.min(left.length, right.length); i++) {
            int result = Long.compare(left[i], right[i]);
            if (result != 0) {
                return result;
            }
        }
        return Integer.compare(left.length, right.length);
    }

    // The items of a series: one per MetaData entry, identified by variable name + occurrence rank
    // (0-based) among same-named entries in this series, in encounter order.
    private static List<String> itemsOf(IneClientImpl.SeriesEntry entry) {
        Map<String, Integer> counts = new HashMap<>();
        List<String> items = new ArrayList<>();
        for (IneClientImpl.MetaValue mv : entry.getMetaData()) {
            int rank = counts.merge(mv.getVariable(), 1, Integer::sum) - 1;
            items.add(mv.getVariable() + ITEM_SEP + rank);
        }
        return items;
    }

    private static String itemDisplayName(String item) {
        int i = item.indexOf(ITEM_SEP);
        String name = item.substring(0, i);
        int rank = Integer.parseInt(item.substring(i + ITEM_SEP.length()));
        return rank == 0 ? name : name + " (" + (rank + 1) + ")";
    }

    private static String groupDisplayName(Set<String> items) {
        return items.stream()
                .map(IneClientConverter::itemDisplayName)
                .distinct()
                .sorted()
                .collect(Collectors.joining(" / "));
    }

    private static Map<String, Integer> variableToGroupIndex(List<VarGroup> groups) {
        Map<String, Integer> result = new HashMap<>();
        for (int i = 0; i < groups.size(); i++) {
            for (String item : groups.get(i).getVariables()) {
                result.put(item, i);
            }
        }
        return result;
    }

    private static String uniqueDimensionId(Set<String> usedIds, String name) {
        String base = toDimensionId(name);
        String id = base;
        for (int suffix = 2; !usedIds.add(id); suffix++) {
            id = base + "_" + suffix;
        }
        return id;
    }

    @lombok.Value
    private static class VarGroup {
        String name;
        Set<String> variables;
        LinkedHashMap<String, String> codes;
        boolean partial;
    }

    static @NonNull String toDimensionId(@NonNull String variableName) {
        String id = java.text.Normalizer.normalize(variableName.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_");
        id = id.replaceAll("^_+|_+$", "");
        return id.isEmpty() ? "VAR" : id;
    }

    static @NonNull DataSet buildDataSet(@NonNull FlowRef flowRef, @NonNull IneClientImpl.SeriesEntry[] series) {
        List<VarGroup> groups = groupVariables(series);
        Map<String, Integer> variableToGroup = variableToGroupIndex(groups);
        int dimCount = groups.size();

        return Arrays.stream(series)
                .map(entry -> toSeries(entry, variableToGroup, dimCount))
                .collect(DataSet.toDataSet(flowRef, Query.ALL));
    }

    private static Series toSeries(
            IneClientImpl.SeriesEntry entry, Map<String, Integer> variableToGroup, int dimCount) {
        Key key = toKey(entry, variableToGroup, dimCount);
        Series.Builder builder = Series.builder().key(key);
        if (!entry.getNombre().trim().isEmpty()) {
            builder.meta(SERIES_TITLE, entry.getNombre().trim());
        }
        for (IneClientImpl.ObsData obs : entry.getData()) {
            Obs sdmxObs = toObs(obs);
            if (sdmxObs != null) {
                builder.obs(sdmxObs);
            }
        }
        return builder.build();
    }

    private static @NonNull Key toKey(IneClientImpl.SeriesEntry entry, Map<String, Integer> itemToGroup, int dimCount) {
        // Each component is the value Id of the item (variable + occurrence rank) that fills that
        // dimension. A dimension not carried by this series (partial dimension) gets an explicit
        // "not applicable" code rather than an empty string, which Key treats as a wildcard and
        // would make the series unmatchable by a fully specified key.
        String[] components = new String[dimCount];
        Arrays.fill(components, NOT_APPLICABLE_CODE);
        List<String> items = itemsOf(entry);
        List<IneClientImpl.MetaValue> meta = entry.getMetaData();
        for (int k = 0; k < items.size(); k++) {
            Integer group = itemToGroup.get(items.get(k));
            if (group != null) {
                components[group] = String.valueOf(meta.get(k).getId());
            }
        }
        return Key.of(components);
    }

    @org.jspecify.annotations.Nullable private static Obs toObs(IneClientImpl.ObsData obs) {
        String fecha = obs.getFecha();
        if (fecha == null) {
            return null;
        }
        LocalDateTime start = parseFecha(fecha);
        if (start == null) {
            return null;
        }
        TimeInterval period = TimeInterval.of(start, getDuration(obs.getPeriodo()));
        Double valor = obs.getValor();
        double value = valor != null ? valor : Double.NaN;
        Obs.Builder builder = Obs.builder().period(period).value(value);
        String tipoDato = obs.getTipoDato();
        if (tipoDato != null && !tipoDato.trim().isEmpty()) {
            builder.meta(OBS_STATUS, tipoDato.trim());
        }
        return builder.build();
    }

    @org.jspecify.annotations.Nullable private static LocalDateTime parseFecha(String fecha) {
        try {
            return OffsetDateTime.parse(fecha, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    .toLocalDateTime();
        } catch (Exception ex) {
            return null;
        }
    }

    // DATOS_TABLA does not expose the periodicity id; the granularity is derived from the
    // T3_Periodo token (e.g. "M12", "QI", "SII"). The Fecha field already gives the period start.
    private static @NonNull Duration getDuration(@org.jspecify.annotations.Nullable String periodo) {
        if (periodo == null) {
            return ANNUAL_DURATION;
        }
        String p = periodo.trim().toUpperCase(Locale.ROOT);
        if (p.matches("M\\d+")) {
            return MONTHLY_DURATION;
        }
        if (p.matches("Q(I{1,3}|IV)")) {
            return QUARTERLY_DURATION;
        }
        if (p.matches("S(I|II)")) {
            return SEMI_ANNUAL_DURATION;
        }
        if (p.matches("W\\d+")) {
            return WEEKLY_DURATION;
        }
        if (p.matches("D\\d+")) {
            return DAILY_DURATION;
        }
        return ANNUAL_DURATION;
    }

    static final String TIME_PERIOD_ID = "TIME_PERIOD";
    static final String OBS_VALUE_ID = "OBS_VALUE";
    static final String SERIES_TITLE = "TITLE";
    static final String OBS_STATUS = "OBS_STATUS";
    static final String NOT_APPLICABLE_CODE = "_Z";
    static final String NOT_APPLICABLE_LABEL = "Not applicable";
    // Permanent status returned with HTTP 200 instead of the data of tables deemed too large.
    static final String VOLUME_RESTRICTION_STATUS = "restricciones de volumen";
    // Separator between a variable name and its occurrence rank inside an internal "item" identifier.
    static final String ITEM_SEP = "\u0001";
    static final sdmxdl.Duration ANNUAL_DURATION = sdmxdl.Duration.parse("P1Y");
    static final sdmxdl.Duration SEMI_ANNUAL_DURATION = sdmxdl.Duration.parse("P6M");
    static final sdmxdl.Duration QUARTERLY_DURATION = sdmxdl.Duration.parse("P3M");
    static final sdmxdl.Duration MONTHLY_DURATION = sdmxdl.Duration.parse("P1M");
    static final sdmxdl.Duration WEEKLY_DURATION = sdmxdl.Duration.parse("P7D");
    static final sdmxdl.Duration DAILY_DURATION = sdmxdl.Duration.parse("P1D");
}
