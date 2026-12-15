/*
 * Copyright 2026 National Bank of Belgium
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

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import nbbrd.design.StaticFactoryMethod;
import org.jspecify.annotations.Nullable;
import sdmxdl.Component;
import sdmxdl.Structure;

/**
 * Read-only pool of the strings known by a structure (component ids and codes)
 * used to share instances between parsed series instead of keeping one copy per series.
 * Its size is bounded by the structure, not by the data.
 */
@lombok.AllArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class StringPool {

    public static final StringPool NONE = new StringPool(Collections.emptyMap());

    @StaticFactoryMethod
    public static @NonNull StringPool of(@NonNull Structure structure) {
        Map<String, String> result = new HashMap<>();
        structure.getDimensions().forEach(component -> putComponent(result, component));
        structure.getAttributes().forEach(component -> putComponent(result, component));
        putString(result, structure.getTimeDimensionId());
        putString(result, structure.getPrimaryMeasureId());
        return new StringPool(Collections.unmodifiableMap(result));
    }

    private final @NonNull Map<String, String> strings;

    public @Nullable String get(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String result = strings.get(value);
        return result != null ? result : value;
    }

    private static void putComponent(Map<String, String> result, Component component) {
        putString(result, component.getId());
        component.getCodes().keySet().forEach(code -> putString(result, code));
    }

    private static void putString(Map<String, String> result, @Nullable String value) {
        if (value != null) {
            result.putIfAbsent(value, value);
        }
    }
}
