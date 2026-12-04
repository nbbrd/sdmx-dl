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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.NonNull;

/**
 * Character trigram cosine similarity scorer.
 * <p>
 * Builds sparse trigram frequency vectors from text and computes
 * cosine similarity between query and document vectors.
 * <p>
 * Trigrams are mapped to integer ids and stored in an inverted index so that a query only visits the documents
 * sharing at least one trigram with it.
 */
final class TrigramIndex {

    private final int docCount;
    private final Map<String, Integer> trigramIds;
    private final Postings[] postingsById;
    private final double[] docNorms;

    private TrigramIndex(int docCount, Map<String, Integer> trigramIds, Postings[] postingsById, double[] docNorms) {
        this.docCount = docCount;
        this.trigramIds = trigramIds;
        this.postingsById = postingsById;
        this.docNorms = docNorms;
    }

    static @NonNull TrigramIndex of(@NonNull String[] documents) {
        int docCount = documents.length;
        Map<String, Integer> trigramIds = new HashMap<>();
        List<Postings> postingsById = new ArrayList<>();
        double[] docNorms = new double[docCount];

        for (int docIdx = 0; docIdx < docCount; docIdx++) {
            Map<String, Integer> vector = buildTrigramVector(documents[docIdx]);
            docNorms[docIdx] = norm(vector);
            for (Map.Entry<String, Integer> entry : vector.entrySet()) {
                Integer id = trigramIds.get(entry.getKey());
                if (id == null) {
                    id = postingsById.size();
                    trigramIds.put(entry.getKey(), id);
                    postingsById.add(new Postings());
                }
                postingsById.get(id).add(docIdx, entry.getValue());
            }
        }

        postingsById.forEach(Postings::trim);
        return new TrigramIndex(docCount, trigramIds, postingsById.toArray(new Postings[0]), docNorms);
    }

    double[] score(@NonNull String query) {
        Map<String, Integer> queryVector = buildTrigramVector(query);
        double queryNorm = norm(queryVector);
        double[] scores = new double[docCount];

        if (queryNorm == 0) return scores;

        for (Map.Entry<String, Integer> entry : queryVector.entrySet()) {
            Integer id = trigramIds.get(entry.getKey());
            if (id == null) continue;
            Postings postings = postingsById[id];
            double queryCount = entry.getValue();
            for (int i = 0; i < postings.size; i++) {
                scores[postings.docs[i]] += queryCount * postings.counts[i];
            }
        }

        for (int i = 0; i < docCount; i++) {
            if (scores[i] != 0) {
                scores[i] /= queryNorm * docNorms[i];
            }
        }

        return scores;
    }

    static Map<String, Integer> buildTrigramVector(String text) {
        String padded = " " + text.toLowerCase(Locale.ROOT) + " ";
        Map<String, Integer> vector = new HashMap<>();
        for (int i = 0; i <= padded.length() - 3; i++) {
            String trigram = padded.substring(i, i + 3);
            vector.merge(trigram, 1, Integer::sum);
        }
        return vector;
    }

    private static double norm(Map<String, Integer> vector) {
        double sum = 0;
        for (int v : vector.values()) {
            sum += (double) v * v;
        }
        return Math.sqrt(sum);
    }

    private static final class Postings {

        private int[] docs = new int[4];
        private int[] counts = new int[4];
        private int size;

        void add(int docIdx, int count) {
            if (size == docs.length) {
                docs = Arrays.copyOf(docs, size * 2);
                counts = Arrays.copyOf(counts, size * 2);
            }
            docs[size] = docIdx;
            counts[size] = count;
            size++;
        }

        void trim() {
            docs = Arrays.copyOf(docs, size);
            counts = Arrays.copyOf(counts, size);
        }
    }
}
