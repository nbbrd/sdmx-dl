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

/**
 * Role of a {@link SearchField} in a {@link SearchDocument}.
 * <p>
 * Roles let scorers treat fields differently without knowing the indexed
 * entity, for example to build an embedding input from titles and bodies only.
 *
 * @see SearchField#getRole()
 */
public enum SearchFieldRole {

    /**
     * Identifier or code (e.g. a flow id, a source id or one of its aliases).
     */
    ID,

    /**
     * Human-readable name or label.
     */
    TITLE,

    /**
     * Longer free text such as a description or enumerated labels.
     */
    BODY,

    /**
     * Surrounding information that qualifies the item (e.g. the source of a flow).
     */
    CONTEXT
}
