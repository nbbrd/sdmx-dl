package sdmxdl.web.spi;

import java.util.List;
import lombok.NonNull;
import nbbrd.design.ThreadSafe;
import nbbrd.service.Quantifier;
import nbbrd.service.ServiceDefinition;
import nbbrd.service.ServiceId;
import nbbrd.service.ServiceSorter;

/**
 * SPI for pluggable search scoring strategies.
 * <p>
 * Each provider contributes a scorer that evaluates documents against a query.
 * Multiple providers can be registered and their results are fused via
 * Reciprocal Rank Fusion by the search engine.
 * <p>
 * Providers are entity-agnostic: they receive {@link SearchDocument documents}
 * made of named, weighted and {@link SearchFieldRole role}-tagged text fields,
 * not domain objects.
 * <p>
 * Only the top-scored candidates of each provider take part in the fusion,
 * and the providers of each {@link ScoringCategory category} share the same
 * total weight, so that adding a semantic provider balances lexical and
 * semantic matching regardless of the number of lexical providers.
 * <p>
 * Built-in providers (BM25, trigram cosine) use rank {@link #BUILTIN_SCORING_RANK}.
 * External providers (e.g., ML-based embeddings) should use higher ranks.
 *
 * @see SearchScorer
 */
@ServiceDefinition(quantifier = Quantifier.MULTIPLE, loaderName = "internal.{{canonicalName}}Loader")
@ThreadSafe
public interface SearchScoringProvider {

    /**
     * Unique identifier for this scoring provider.
     */
    @ServiceId(pattern = ServiceId.SCREAMING_SNAKE_CASE)
    @NonNull String getScoringId();

    /**
     * Rank for ordering providers. Higher rank = higher priority.
     * Built-in providers use rank {@link #BUILTIN_SCORING_RANK}.
     */
    @ServiceSorter(reverse = true)
    int getScoringRank();

    /**
     * Category of this scoring provider (lexical or semantic).
     *
     * @return the scoring category, never null
     * @see ScoringCategory
     */
    @NonNull ScoringCategory getScoringCategory();

    /**
     * Create a scorer for the given documents.
     * Called once when the search index is built; the returned scorer
     * is invoked for each query.
     *
     * <p>
     * Expensive derived data (such as embeddings) should be computed beforehand
     * and looked up by {@link SearchDocument#getContentKey()}, since this method
     * is called synchronously on the search path.
     *
     * @param documents the documents to index, in corpus order
     * @return a scorer function
     */
    @NonNull SearchScorer createScorer(@NonNull List<SearchDocument> documents);

    int BUILTIN_SCORING_RANK = 0;
    int EXTERNAL_SCORING_RANK = Byte.MAX_VALUE;
}
