package sdmxdl;

import java.io.IOException;

/**
 * Signals that a data request matches more series than allowed, so that it is stopped before
 * exhausting memory. The usual remedy is to narrow the key of the request.
 *
 * <p>It extends {@link IOException} so that callers that only expect I/O failures keep working,
 * while callers that need to tell this case apart from other failures can catch it.
 */
public final class TooManySeriesException extends IOException {

    private final long limit;

    public TooManySeriesException(String message, long limit) {
        super(message);
        this.limit = limit;
    }

    /**
     * Gets the maximum number of series that was exceeded.
     *
     * @return a positive number
     */
    public long getLimit() {
        return limit;
    }
}
