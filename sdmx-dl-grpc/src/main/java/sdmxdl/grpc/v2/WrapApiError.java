package sdmxdl.grpc.v2;

import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import jakarta.interceptor.InterceptorBinding;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

/**
 * Converts the errors of MCP tools into tool errors whose message is the {@link ApiError#detail() detail} of
 * {@link ApiError}, so that MCP reports the same errors as gRPC and REST. Internal errors are left untouched.
 */
@InterceptorBinding
@Retention(RUNTIME)
@Target({TYPE, METHOD})
@interface WrapApiError {}
