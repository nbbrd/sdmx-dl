package internal.sdmxdl.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RankFusionTest {

    @Test
    void fuseShouldReturnEmptyArrayForNoInputs() {
        assertThat(RankFusion.fuse()).isEmpty();
    }

    @Test
    void fuseShouldPreserveRankingOfSingleScoreArray() {
        double[] scores = {3.0, 1.0, 2.0};
        double[] fused = RankFusion.fuse(scores);
        assertThat(fused[0]).isGreaterThan(fused[2]);
        assertThat(fused[2]).isGreaterThan(fused[1]);
    }

    @Test
    void fuseShouldCombineMultipleScoreArrays() {
        double[] scores1 = {3.0, 1.0, 2.0};
        double[] scores2 = {1.0, 3.0, 2.0};
        double[] fused = RankFusion.fuse(scores1, scores2);
        assertThat(fused).hasSize(3);
        assertThat(fused[0]).isGreaterThan(0);
        assertThat(fused[1]).isGreaterThan(0);
        assertThat(fused[2]).isGreaterThan(0);
    }

    @Test
    void fuseShouldBoostDocumentsRankedHighInBothArrays() {
        double[] scores1 = {5.0, 1.0, 3.0};
        double[] scores2 = {4.0, 2.0, 1.0};
        double[] fused = RankFusion.fuse(scores1, scores2);
        assertThat(fused[0]).isGreaterThan(fused[1]);
        assertThat(fused[0]).isGreaterThan(fused[2]);
    }

    @Test
    void fuseShouldAssignZeroScoreToDocumentsWithZeroInAllArrays() {
        double[] scores1 = {1.0, 0.0};
        double[] scores2 = {2.0, 0.0};
        double[] fused = RankFusion.fuse(scores1, scores2);
        assertThat(fused[0]).isGreaterThan(0);
        assertThat(fused[1]).isEqualTo(0.0);
    }

    @Test
    void fuseShouldHandleDocumentScoringInOnlyOneArray() {
        double[] scores1 = {1.0, 0.0};
        double[] scores2 = {0.0, 1.0};
        double[] fused = RankFusion.fuse(scores1, scores2);
        assertThat(fused[0]).isGreaterThan(0);
        assertThat(fused[1]).isGreaterThan(0);
    }

    @Test
    void fuseShouldHandleSingleDocumentArray() {
        double[] scores = {5.0};
        double[] fused = RankFusion.fuse(scores);
        assertThat(fused).hasSize(1);
        assertThat(fused[0]).isGreaterThan(0);
    }

    @Test
    void fuseShouldHandleAllZeroScores() {
        double[] scores = {0.0, 0.0, 0.0};
        double[] fused = RankFusion.fuse(scores);
        assertThat(fused).containsExactly(0.0, 0.0, 0.0);
    }

    @Test
    void fuseShouldAssignPositiveScoresToAllDocumentsWithPositiveInput() {
        double[] scores1 = {1.0, 1.0, 1.0};
        double[] fused = RankFusion.fuse(scores1);
        assertThat(fused[0]).isGreaterThan(0);
        assertThat(fused[1]).isGreaterThan(0);
        assertThat(fused[2]).isGreaterThan(0);
    }

    @Test
    void fuseShouldKeepOnlyTopCandidatesOfEachArray() {
        double[] scores1 = {4.0, 3.0, 2.0, 1.0};
        double[] scores2 = {0.0, 0.0, 0.0, 1.0};
        assertThat(RankFusion.fuse(new double[] {1, 1}, 2, scores1, scores2))
                .containsExactly(1.0 / 61, 1.0 / 62, 0.0, 1.0 / 61);
    }

    @Test
    void fuseShouldApplyArrayWeights() {
        double[] scores1 = {2.0, 1.0};
        double[] scores2 = {1.0, 2.0};
        double[] fused = RankFusion.fuse(new double[] {1, 3}, 10, scores1, scores2);
        assertThat(fused[1]).isGreaterThan(fused[0]);
        assertThat(fused[0]).isEqualTo(1.0 / 61 + 3.0 / 62);
        assertThat(RankFusion.maxScore(new double[] {1, 3})).isEqualTo(4.0 / 61);
    }

    @Test
    void fuseShouldRejectMismatchedWeights() {
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> RankFusion.fuse(new double[] {1}, 10, new double[] {1}, new double[] {1}));
    }
}
