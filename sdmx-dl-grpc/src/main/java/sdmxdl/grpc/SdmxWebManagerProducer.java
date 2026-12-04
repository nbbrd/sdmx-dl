package sdmxdl.grpc;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import sdmxdl.web.SdmxWebManager;

@Singleton
public class SdmxWebManagerProducer {

    @ConfigProperty(name = "sdmxdl.search.flow-index.enabled", defaultValue = "true")
    boolean flowIndexEnabled;

    @ConfigProperty(name = "sdmxdl.search.flow-index.ttl", defaultValue = "PT3H")
    Duration flowIndexTtl;

    // Note: SdmxWebManager is final (@lombok.Value), so it cannot be proxied.
    // @Singleton is a pseudo-scope that needs no client proxy while still sharing a single instance.
    @Produces
    public SdmxWebManager sdmxWebManager() {
        return SdmxWebManager.ofServiceLoader().toBuilder()
                .flowIndexEnabled(flowIndexEnabled)
                .flowIndexTtl(flowIndexTtl)
                .build()
                .warmupAsync();
    }
}
