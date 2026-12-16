package sdmxdl.provider.connectors.drivers;

import static sdmxdl.provider.connectors.drivers.ConnectorsRestClient.CONNECTORS_CONNECTION_PROPERTIES;

import it.bancaditalia.oss.sdmx.client.AbstractRestSdmxClient;
import it.bancaditalia.oss.sdmx.exceptions.SdmxException;
import java.net.URISyntaxException;
import java.util.List;
import java.util.function.Supplier;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import sdmxdl.format.ObsParser;
import sdmxdl.provider.HasMarker;
import sdmxdl.provider.PropertiesSupport;
import sdmxdl.provider.web.RestClient;
import sdmxdl.provider.web.RestClientFactory;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.WebContext;

@ThreadSafe
@DirectImpl
@lombok.Builder
final class SpecificRestClientFactory implements RestClientFactory {

    private final @NonNull SpecificSupplier supplier;

    @lombok.Builder.Default
    private final @NonNull Supplier<ObsParser> obsFactory = ObsParser::newDefault;

    @lombok.Singular
    private final @NonNull List<BaseProperty> properties;

    @Override
    public @NonNull List<BaseProperty> getClientProperties() {
        return PropertiesSupport.merge(CONNECTORS_CONNECTION_PROPERTIES, properties);
    }

    @Override
    public @NonNull RestClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
        try {
            AbstractRestSdmxClient<?> client = supplier.get(source.getEndpoint());
            return new ConnectorsRestClient(HasMarker.of(source), client, obsFactory);
        } catch (SdmxException | URISyntaxException ex) {
            throw new RuntimeException(ex);
        }
    }
}
