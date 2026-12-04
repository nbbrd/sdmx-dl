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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.stream.Collectors;
import lombok.NonNull;

/**
 * An entity-agnostic document indexed by a {@link SearchScoringProvider}.
 * <p>
 * A document is an ordered list of {@link SearchField fields}. Its
 * {@link #getContentKey() content key} identifies its text deterministically,
 * so that expensive derived data such as embeddings can be computed once,
 * stored or downloaded, and reused across runs and machines.
 *
 * @see SearchScoringProvider#createScorer(List)
 */
@lombok.Value
@lombok.Builder(toBuilder = true)
public class SearchDocument {

    /**
     * Version of the canonical form used by {@link #getContentKey()}.
     * It changes whenever that form changes, invalidating derived data.
     */
    public static final int CONTENT_KEY_VERSION = 1;

    @lombok.Singular
    List<SearchField> fields;

    /**
     * Hex-encoded SHA-256 digest of a canonical form of this document made of
     * {@link #CONTENT_KEY_VERSION} and of the role and text of each non-empty field.
     * Field names and weights are not part of it since they don't change the content.
     */
    @lombok.Getter(lazy = true)
    @lombok.EqualsAndHashCode.Exclude
    @lombok.ToString.Exclude
    String contentKey = computeContentKey(fields);

    /**
     * Joins the non-empty texts of all fields with a space, in field order.
     *
     * @return a non-null text, possibly empty
     */
    public @NonNull String getText() {
        return fields.stream()
                .map(SearchField::getText)
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining(" "));
    }

    /**
     * Joins the non-empty texts of the fields having the given role with a space, in field order.
     *
     * @param role the role of the fields to join
     * @return a non-null text, possibly empty
     */
    public @NonNull String getText(@NonNull SearchFieldRole role) {
        return fields.stream()
                .filter(field -> field.getRole() == role)
                .map(SearchField::getText)
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining(" "));
    }

    private static String computeContentKey(List<SearchField> fields) {
        StringBuilder canonical = new StringBuilder();
        canonical.append("v").append(CONTENT_KEY_VERSION);
        for (SearchField field : fields) {
            String text = field.getText();
            if (!text.isEmpty()) {
                // length-prefixed so that no separator can be confused with the text
                canonical
                        .append('|')
                        .append(field.getRole().name())
                        .append(':')
                        .append(text.length())
                        .append(':')
                        .append(text);
            }
        }
        return toHex(sha256(canonical.toString().getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String toHex(byte[] bytes) {
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            result[i * 2] = HEX_DIGITS[(bytes[i] >> 4) & 0xF];
            result[i * 2 + 1] = HEX_DIGITS[bytes[i] & 0xF];
        }
        return new String(result);
    }

    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();
}
