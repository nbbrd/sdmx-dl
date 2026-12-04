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
package internal.sdmxdl.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import sdmxdl.web.spi.SearchDocument;
import sdmxdl.web.spi.SearchField;
import sdmxdl.web.spi.SearchFieldRole;
import sdmxdl.web.spi.SearchScorer;

class TrigramScoringProviderTest {

    private static final SearchDocument DOC_EXR =
            doc("EXR", "Euro foreign exchange reference rates", "Exchange rates of the euro");
    private static final SearchDocument DOC_ICP = doc("ICP", "Indices of consumer prices", "Harmonised indices");

    @Test
    void getScoringIdShouldReturnTrigramCosine() {
        assertThat(new TrigramScoringProvider().getScoringId()).isEqualTo("TRIGRAM_COSINE");
    }

    @Test
    void getScoringRankShouldReturnBuiltinRank() {
        assertThat(new TrigramScoringProvider().getScoringRank()).isEqualTo(0);
    }

    @Test
    void createScorerShouldReturnScorerThatScoresMatchingDocs() {
        List<SearchDocument> docs = Arrays.asList(DOC_EXR, DOC_ICP);
        SearchScorer scorer = new TrigramScoringProvider().createScorer(docs);
        double[] scores = scorer.score("exchange");
        assertThat(scores).hasSize(2);
        assertThat(scores[0]).isGreaterThan(scores[1]);
    }

    @Test
    void createScorerShouldHandleEmptyDocList() {
        SearchScorer scorer = new TrigramScoringProvider().createScorer(Collections.emptyList());
        assertThat(scorer.score("EXR")).isEmpty();
    }

    @Test
    void createScorerShouldHandleEmptyField() {
        SearchDocument doc = doc("BOP", "Balance of payments", "");
        SearchScorer scorer = new TrigramScoringProvider().createScorer(Collections.singletonList(doc));
        double[] scores = scorer.score("BOP");
        assertThat(scores[0]).isGreaterThan(0);
    }

    @Test
    void createScorerShouldTolerateTypos() {
        SearchScorer scorer = new TrigramScoringProvider().createScorer(Collections.singletonList(DOC_EXR));
        double[] exact = scorer.score("exchange");
        double[] typo = scorer.score("exchagne");
        assertThat(typo[0]).isGreaterThan(0);
        assertThat(exact[0]).isGreaterThan(typo[0]);
    }

    private static SearchDocument doc(String id, String name, String description) {
        return SearchDocument.builder()
                .field(SearchField.of("id", SearchFieldRole.ID, 3.0, id))
                .field(SearchField.of("name", SearchFieldRole.TITLE, 2.0, name))
                .field(SearchField.of("description", SearchFieldRole.BODY, 1.0, description))
                .build();
    }
}
