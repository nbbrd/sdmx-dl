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

import java.util.Arrays;
import lombok.NonNull;

/**
 * Weighted Reciprocal Rank Fusion (RRF) — merges multiple ranked score arrays
 * into a single fused score array.
 * <p>
 * Formula: {@code RRF_score(doc) = Σ w_i/(k + rank_i)} where k=60 (standard constant).
 * Only the top {@code candidates} documents with a positive score of each array
 * contribute, so that scorers giving a small positive score to almost every
 * document (such as embedding similarity) don't flood the results.
 */
@lombok.experimental.UtilityClass
class RankFusion {

    private static final double K = 60.0;

    /**
     * Default number of top-scored documents of each score array that take part in the fusion.
     */
    static final int CANDIDATES = 100;

    /**
     * Highest fused score, reached by a document ranked first in every unweighted score array.
     *
     * @param arrayCount the number of fused score arrays
     * @return the maximum fused score
     */
    static double maxScore(int arrayCount) {
        return arrayCount / (K + 1);
    }

    /**
     * Highest fused score, reached by a document ranked first in every weighted score array.
     *
     * @param weights the weight of each score array
     * @return the maximum fused score
     */
    static double maxScore(double @NonNull [] weights) {
        double sum = 0;
        for (double weight : weights) sum += weight;
        return sum / (K + 1);
    }

    /**
     * Fuse multiple unweighted score arrays using Reciprocal Rank Fusion
     * with {@link #CANDIDATES} candidates per array.
     *
     * @param scoreArrays one or more score arrays, all of the same length
     * @return fused scores, one per document
     */
    static double[] fuse(double[] @NonNull ... scoreArrays) {
        double[] weights = new double[scoreArrays.length];
        Arrays.fill(weights, 1.0);
        return fuse(weights, CANDIDATES, scoreArrays);
    }

    /**
     * Fuse multiple weighted score arrays using Reciprocal Rank Fusion.
     *
     * @param weights     the weight of each score array
     * @param candidates  the maximum number of top-scored documents of each array that contribute
     * @param scoreArrays one or more score arrays, all of the same length
     * @return fused scores, one per document; 0 for documents that are not a candidate of any array
     */
    static double[] fuse(double @NonNull [] weights, int candidates, double[] @NonNull ... scoreArrays) {
        if (weights.length != scoreArrays.length) {
            throw new IllegalArgumentException("Expected one weight per score array");
        }
        if (scoreArrays.length == 0) {
            return new double[0];
        }

        int docCount = scoreArrays[0].length;
        double[] fused = new double[docCount];

        for (int a = 0; a < scoreArrays.length; a++) {
            double[] scores = scoreArrays[a];
            int[] top = topCandidates(scores, candidates);
            for (int rank = 0; rank < top.length; rank++) {
                fused[top[rank]] += weights[a] / (K + rank + 1);
            }
        }

        return fused;
    }

    private static int[] topCandidates(double[] scores, int candidates) {
        int positiveCount = 0;
        for (double score : scores) {
            if (score > 0) positiveCount++;
        }
        Integer[] positives = new Integer[positiveCount];
        for (int i = 0, j = 0; i < scores.length; i++) {
            if (scores[i] > 0) positives[j++] = i;
        }
        // stable sort: ties keep the corpus order
        Arrays.sort(positives, (a, b) -> Double.compare(scores[b], scores[a]));
        int[] result = new int[Math.min(candidates, positiveCount)];
        for (int i = 0; i < result.length; i++) {
            result[i] = positives[i];
        }
        return result;
    }
}
