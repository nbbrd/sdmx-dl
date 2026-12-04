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
package sdmxdl.web.spi;

import lombok.NonNull;

/**
 * A named, weighted and role-tagged text field of a {@link SearchDocument}.
 *
 * @see SearchDocument
 */
@lombok.Value(staticConstructor = "of")
public class SearchField {

    /**
     * Name of the field, stable for a given kind of document (e.g. {@code "flowName"}).
     */
    @NonNull String name;

    /**
     * Role of the field.
     */
    @NonNull SearchFieldRole role;

    /**
     * Relative weight of the field for lexical scorers; higher means more important.
     */
    double weight;

    /**
     * Text of the field, possibly empty.
     */
    @NonNull String text;
}
