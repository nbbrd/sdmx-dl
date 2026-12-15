package sdmxdl.grpc.v2;

import io.quarkiverse.mcp.server.ToolCallException;
import jakarta.annotation.Priority;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;

@WrapApiError
@Interceptor
@Priority(Interceptor.Priority.LIBRARY_BEFORE)
class WrapApiErrorInterceptor {

    @AroundInvoke
    Object aroundInvoke(InvocationContext context) throws Exception {
        try {
            return context.proceed();
        } catch (ToolCallException ex) {
            throw ex;
        } catch (Exception ex) {
            ApiError error = ApiError.of(ex);
            if (ApiError.INTERNAL_ERROR.equals(error.reason())) {
                throw ex;
            }
            throw new ToolCallException(error.detail(), ex);
        }
    }
}
