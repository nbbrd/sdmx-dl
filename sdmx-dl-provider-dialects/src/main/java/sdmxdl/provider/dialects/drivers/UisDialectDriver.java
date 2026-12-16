/*
 * Copyright 2024 National Bank of Belgium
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
package sdmxdl.provider.dialects.drivers;

import static sdmxdl.Confidentiality.PUBLIC;
import static sdmxdl.provider.web.DriverProperties.CACHE_DATA_TTL_PROPERTY;
import static sdmxdl.provider.web.DriverProperties.CACHE_META_TTL_PROPERTY;

import java.util.Arrays;
import java.util.List;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.text.BaseProperty;
import nbbrd.service.ServiceProvider;
import sdmxdl.provider.HasMarker;
import sdmxdl.provider.ri.http.HttpFactory;
import sdmxdl.provider.ri.http.HttpManager;
import sdmxdl.provider.web.ClientDecoration;
import sdmxdl.provider.web.ClientFactory;
import sdmxdl.provider.web.ConnectionFactorySupport;
import sdmxdl.provider.web.DriverSupport;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

/**
 * Driver for the UIS Data API (https://api.uis.unesco.org).
 * <p>
 * This driver connects to the new UNESCO Institute for Statistics REST+JSON API
 * (OpenAPI specification available at https://api.uis.unesco.org/api/public/documentation/).
 * It maps UIS indicators to SDMX-DL flows, with GEO_UNIT as the single key dimension.
 *
 * @see <a href="https://api.uis.unesco.org/api/public/documentation/">UIS Data API documentation</a>
 */
@DirectImpl
@ServiceProvider
public final class UisDialectDriver implements Driver {

    private static final String DIALECTS_UIS = "DIALECTS_UIS";

    @lombok.experimental.Delegate
    private final DriverSupport support = DriverSupport.builder()
            .id(DIALECTS_UIS)
            .rank(NATIVE_DRIVER_RANK)
            .connector(ConnectionFactorySupport.<UisClient>builder()
                    .factory(new UisClientOnLaziness(new UisClientOnImpl()))
                    .decoration(new UisClientOnCaching())
                    .adapter(UisConnection::new)
                    .build())
            .source(WebSource.builder()
                    .id("UIS")
                    .name("en", "Unesco Institute for Statistics")
                    .name("fr", "Unesco Institut de statistique")
                    .driver(DIALECTS_UIS)
                    .confidentiality(PUBLIC)
                    .iconOf("sdmx-dl:icon/UIS")
                    .endpointOf("https://api.uis.unesco.org")
                    .websiteOf("https://databrowser.uis.unesco.org")
                    .monitorOf("upptime:/nbbrd/sdmx-upptime/UIS")
                    .monitorWebsiteOf("https://nbbrd.github.io/sdmx-upptime/history/uis")
                    .build())
            .build();

    @ThreadSafe
    @DirectImpl
    @lombok.AllArgsConstructor
    static final class UisClientOnLaziness implements ClientFactory<UisClient> {

        private final @NonNull ClientFactory<UisClient> delegate;

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return delegate.getClientProperties();
        }

        @Override
        public @NonNull UisClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return new UisClientWithLaziness(() -> delegate.createClient(source, context));
        }
    }

    @VisibleForTesting
    @ThreadSafe
    @DirectImpl
    static final class UisClientOnImpl implements ClientFactory<UisClient> {

        private final HttpFactory transport = HttpManager.getHttpFactory();

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return transport.getHttpClientProperties();
        }

        @Override
        public @NonNull UisClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return new UisClientImpl(
                    HasMarker.of(source), source.getEndpoint(), transport.createHttpClient(source, context));
        }
    }

    @VisibleForTesting
    @ThreadSafe
    @DirectImpl
    static final class UisClientOnCaching implements ClientDecoration<UisClient> {

        @Override
        public @NonNull List<BaseProperty> getDecoratorProperties() {
            return Arrays.asList(CACHE_META_TTL_PROPERTY, CACHE_DATA_TTL_PROPERTY);
        }

        @Override
        public @NonNull UisClient decorate(
                @NonNull UisClient client, @NonNull WebSource source, @NonNull WebContext context) {
            return UisClientWithCaching.of(
                    client,
                    context.getDriverCache(source),
                    CACHE_META_TTL_PROPERTY.get(source.getProperties()),
                    CACHE_DATA_TTL_PROPERTY.get(source.getProperties()),
                    source);
        }
    }
}
