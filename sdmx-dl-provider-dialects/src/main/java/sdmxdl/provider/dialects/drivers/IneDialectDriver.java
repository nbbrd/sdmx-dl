/*
 * Copyright 2026 National Bank of Belgium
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

import java.util.*;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.text.BaseProperty;
import nbbrd.service.ServiceProvider;
import sdmxdl.*;
import sdmxdl.provider.*;
import sdmxdl.provider.ri.http.HttpFactory;
import sdmxdl.provider.ri.http.HttpManager;
import sdmxdl.provider.web.*;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

/**
 * Driver for the INE (Instituto Nacional de Estadística) JSON API.
 * <p>
 * Connects to the Spanish National Statistics Institute REST+JSON API
 * at {@code https://servicios.ine.es/wstempus/js}.
 * <p>
 * Mapping:
 * <ul>
 *   <li>INE statistical operations → {@link Database} objects</li>
 *   <li>Tables within each operation → {@link Flow} objects</li>
 *   <li>Series within a table → {@link Series} objects keyed by metadata variables</li>
 *   <li>Observations → {@link Obs} objects with period derived from {@code Fecha} and {@code FK_Periodicidad}</li>
 * </ul>
 *
 * @see <a href="https://www.ine.es/dyngs/DataLab/es/manual.htm?cid=1259945948443">INE DataLab API documentation</a>
 */
@DirectImpl
@ServiceProvider
public final class IneDialectDriver implements Driver {

    private static final String DIALECTS_INE = "DIALECTS_INE";

    @lombok.experimental.Delegate
    private final DriverSupport support = DriverSupport.builder()
            .id(DIALECTS_INE)
            .rank(NATIVE_DRIVER_RANK)
            .connector(ConnectionFactorySupport.<IneClient>builder()
                    .factory(new IneClientOnLaziness(new IneClientOnImpl()))
                    .decoration(new IneClientOnCaching())
                    .adapter(IneConnection::new)
                    .build())
            .source(WebSource.builder()
                    .id("INE")
                    .name("en", "National Statistics Institute of Spain")
                    .name("es", "Instituto Nacional de Estadística")
                    .driver(DIALECTS_INE)
                    .confidentiality(PUBLIC)
                    .iconOf("sdmx-dl:icon/INE")
                    .endpointOf("https://servicios.ine.es/wstempus/jsCache")
                    .websiteOf("https://www.ine.es/dyngs/INEbase/listaoperaciones.htm")
                    .monitorOf("upptime:/nbbrd/sdmx-upptime/INE")
                    .monitorWebsiteOf("https://nbbrd.github.io/sdmx-upptime/history/ine")
                    .build())
            .build();

    @VisibleForTesting
    @ThreadSafe
    @DirectImpl
    static final class IneClientOnImpl implements ClientFactory<IneClient> {

        private final HttpFactory transport = HttpManager.getHttpFactory();

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return transport.getHttpClientProperties();
        }

        @Override
        public @NonNull IneClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return new IneClientImpl(
                    HasMarker.of(source), source.getEndpoint(), transport.createHttpClient(source, context));
        }
    }

    @ThreadSafe
    @DirectImpl
    @lombok.AllArgsConstructor
    static final class IneClientOnLaziness implements ClientFactory<IneClient> {

        private final @NonNull ClientFactory<IneClient> delegate;

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return delegate.getClientProperties();
        }

        @Override
        public @NonNull IneClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return new IneClientWithLaziness(() -> delegate.createClient(source, context));
        }
    }

    @VisibleForTesting
    @ThreadSafe
    @DirectImpl
    static final class IneClientOnCaching implements ClientDecoration<IneClient> {

        @Override
        public @NonNull List<BaseProperty> getDecoratorProperties() {
            return Arrays.asList(CACHE_META_TTL_PROPERTY, CACHE_DATA_TTL_PROPERTY);
        }

        @Override
        public @NonNull IneClient decorate(
                @NonNull IneClient client, @NonNull WebSource source, @NonNull WebContext context) {
            return IneClientWithCaching.of(
                    client,
                    context.getDriverCache(source),
                    CACHE_META_TTL_PROPERTY.get(source.getProperties()),
                    CACHE_DATA_TTL_PROPERTY.get(source.getProperties()),
                    source);
        }
    }
}
