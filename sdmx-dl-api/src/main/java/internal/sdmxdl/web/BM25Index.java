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

import java.util.*;
import lombok.NonNull;
import sdmxdl.web.spi.SearchDocument;
import sdmxdl.web.spi.SearchField;
import sdmxdl.web.spi.SearchFieldRole;

/**
 * BM25 scoring over tokenized document fields.
 * <p>
 * Term frequencies are weighted by the weight of the field they appear in.
 * Standard BM25 parameters: k1=1.2, b=0.75.
 * <p>
 * Terms are stored in an inverted index so that a query only visits the documents containing its terms.
 */
final class BM25Index {

    private static final double K1 = 1.2;
    private static final double B = 0.75;

    private final int docCount;
    private final double[] lengthNorms;
    private final Map<String, Postings> postingsByTerm;

    private BM25Index(int docCount, double[] lengthNorms, Map<String, Postings> postingsByTerm) {
        this.docCount = docCount;
        this.lengthNorms = lengthNorms;
        this.postingsByTerm = postingsByTerm;
    }

    static @NonNull BM25Index of(@NonNull List<String[]> documents, double[] fieldWeights) {
        List<SearchDocument> result = new ArrayList<>(documents.size());
        for (String[] fields : documents) {
            SearchDocument.Builder doc = SearchDocument.builder();
            for (int f = 0; f < fieldWeights.length; f++) {
                doc.field(SearchField.of("field" + f, SearchFieldRole.BODY, fieldWeights[f], fields[f]));
            }
            result.add(doc.build());
        }
        return ofDocuments(result);
    }

    static @NonNull BM25Index ofDocuments(@NonNull List<SearchDocument> documents) {
        int docCount = documents.size();
        int[] docLengths = new int[docCount];
        Map<String, Postings> postingsByTerm = new HashMap<>();
        long totalLength = 0;

        for (int docIdx = 0; docIdx < docCount; docIdx++) {
            Map<String, double[]> weightedFreqs = new LinkedHashMap<>();
            for (SearchField field : documents.get(docIdx).getFields()) {
                List<String> tokens = Tokenizer.tokenize(field.getText());
                docLengths[docIdx] += tokens.size();
                for (String token : tokens) {
                    weightedFreqs.computeIfAbsent(token, k -> new double[1])[0] += field.getWeight();
                }
            }
            totalLength += docLengths[docIdx];
            for (Map.Entry<String, double[]> entry : weightedFreqs.entrySet()) {
                postingsByTerm
                        .computeIfAbsent(entry.getKey(), k -> new Postings())
                        .add(docIdx, entry.getValue()[0]);
            }
        }

        double avgDocLength = docCount > 0 ? (double) totalLength / docCount : 0;
        double[] lengthNorms = new double[docCount];
        for (int docIdx = 0; docIdx < docCount; docIdx++) {
            lengthNorms[docIdx] = 1 - B + B * docLengths[docIdx] / avgDocLength;
        }
        postingsByTerm.values().forEach(Postings::trim);
        return new BM25Index(docCount, lengthNorms, postingsByTerm);
    }

    double[] score(@NonNull String query) {
        double[] scores = new double[docCount];

        for (String qTerm : Tokenizer.tokenize(query)) {
            Postings postings = postingsByTerm.get(qTerm);
            if (postings == null) continue;
            int df = postings.size;
            double idf = Math.log(1 + (docCount - df + 0.5) / (df + 0.5));

            for (int i = 0; i < df; i++) {
                int docIdx = postings.docs[i];
                double wf = postings.weightedFreqs[i];
                double tf = wf / (K1 * lengthNorms[docIdx] + wf);
                scores[docIdx] += idf * tf;
            }
        }

        return scores;
    }

    private static final class Postings {

        private int[] docs = new int[4];
        private double[] weightedFreqs = new double[4];
        private int size;

        void add(int docIdx, double weightedFreq) {
            if (size == docs.length) {
                docs = Arrays.copyOf(docs, size * 2);
                weightedFreqs = Arrays.copyOf(weightedFreqs, size * 2);
            }
            docs[size] = docIdx;
            weightedFreqs[size] = weightedFreq;
            size++;
        }

        void trim() {
            docs = Arrays.copyOf(docs, size);
            weightedFreqs = Arrays.copyOf(weightedFreqs, size);
        }
    }
}
