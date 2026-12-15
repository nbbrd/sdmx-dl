package sdmxdl.grpc.v2;

import static org.assertj.core.api.Assertions.assertThat;

import io.grpc.Status;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeParseException;
import nbbrd.io.http.ext.ThrowingStatusException;
import org.junit.jupiter.api.Test;
import sdmxdl.TimeInterval;

public class ApiErrorTest {

    @Test
    public void testInvalidPeriod() {
        DateTimeParseException ex = parseError();
        assertThat(ApiError.of(ex))
                .returns(Status.Code.INVALID_ARGUMENT, ApiError::grpcCode)
                .returns(400, ApiError::httpStatus)
                .returns(ApiError.INVALID_ARGUMENT, ApiError::reason);
    }

    @Test
    public void testUpstreamStatus() {
        IOException ex = new IOException("wrapped", new ThrowingStatusException(400));
        assertThat(ApiError.of(new UncheckedIOException(ex)))
                .returns(Status.Code.INVALID_ARGUMENT, ApiError::grpcCode)
                .returns(400, ApiError::httpStatus)
                .returns(ApiError.UPSTREAM_HTTP_ERROR, ApiError::reason)
                .returns("HTTP 400", ApiError::detail)
                .returns(400, ApiError::upstreamStatus);
    }

    private static DateTimeParseException parseError() {
        try {
            TimeInterval.parseStart("foo");
        } catch (DateTimeParseException ex) {
            return ex;
        }
        throw new AssertionError("Expecting a parse error");
    }
}
