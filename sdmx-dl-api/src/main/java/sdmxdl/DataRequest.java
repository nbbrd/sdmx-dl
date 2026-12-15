package sdmxdl;

import java.time.LocalDateTime;
import lombok.NonNull;
import org.jspecify.annotations.Nullable;

@lombok.Value
@lombok.Builder
public class DataRequest implements Request {

    @NonNull @lombok.Builder.Default
    DatabaseRef database = DatabaseRef.NO_DATABASE;

    @NonNull FlowRef flow;

    @NonNull @lombok.Builder.Default
    Key key = Key.ALL;

    @NonNull @lombok.Builder.Default
    Detail detail = Detail.FULL;

    @NonNull @lombok.Builder.Default
    Languages languages = Languages.ANY;

    @Nullable LocalDateTime startPeriod;

    @Nullable LocalDateTime endPeriod;

    /**
     * Keep only the first N observations of each series; {@code null} or {@code 0} means no limit.
     */
    @Nullable Integer firstNObservations;

    /**
     * Keep only the last N observations of each series; {@code null} or {@code 0} means no limit.
     */
    @Nullable Integer lastNObservations;

    /**
     * Number of series to skip, sorted by key, to page through them.
     */
    @lombok.Builder.Default
    int seriesOffset = 0;

    /**
     * Maximum number of series to return after {@link #seriesOffset}; {@code null} or {@code 0} means no
     * limit.
     */
    @Nullable Integer seriesLimit;

    /**
     * Tells whether this request pages the series ({@link #seriesOffset} or {@link #seriesLimit} is set).
     *
     * @return true if the series are paged
     */
    public boolean isSeriesPaged() {
        return seriesOffset != 0 || seriesLimit != null;
    }

    /**
     * Validates the series paging and the observation filters, independently of any structure.
     *
     * @return {@code null} if they are valid, or an error message describing the first violation found
     */
    public @Nullable String validateFilters() {
        if (seriesOffset < 0) {
            return "Invalid series offset: " + seriesOffset;
        }
        if (seriesLimit != null && seriesLimit < 0) {
            return "Invalid series limit: " + seriesLimit;
        }
        return toQuery().validateObsFilters();
    }

    public @NonNull Query toQuery() {
        return Query.builder()
                .key(getKey())
                .detail(getDetail())
                .startPeriod(getStartPeriod())
                .endPeriod(getEndPeriod())
                .firstNObservations(getFirstNObservations())
                .lastNObservations(getLastNObservations())
                .build();
    }

    @Override
    public <T> T accept(@NonNull RequestVisitor<T> visitor) {
        return visitor.visitData(this);
    }

    public static final class Builder {

        public Builder firstNObservations(@Nullable Integer firstNObservations) {
            this.firstNObservations = Query.zeroToNoLimit(firstNObservations);
            return this;
        }

        public Builder lastNObservations(@Nullable Integer lastNObservations) {
            this.lastNObservations = Query.zeroToNoLimit(lastNObservations);
            return this;
        }

        public Builder seriesLimit(@Nullable Integer seriesLimit) {
            this.seriesLimit = Query.zeroToNoLimit(seriesLimit);
            return this;
        }

        public Builder databaseOf(@NonNull String database) {
            return database(DatabaseRef.parse(database));
        }

        public Builder flowOf(@NonNull String flow) {
            return flow(FlowRef.parse(flow));
        }

        public Builder keyOf(@NonNull String key) {
            return key(Key.parse(key));
        }

        public Builder detailOf(@NonNull String detail) {
            return detail(Detail.valueOf(detail));
        }

        public Builder languagesOf(@NonNull String languages) {
            return languages(Languages.parse(languages));
        }

        public Builder startPeriodOf(@Nullable String startPeriod) {
            return startPeriod != null ? startPeriod(TimeInterval.parseStart(startPeriod)) : this;
        }

        public Builder endPeriodOf(@Nullable String endPeriod) {
            return endPeriod != null ? endPeriod(TimeInterval.parseEnd(endPeriod)) : this;
        }
    }
}
