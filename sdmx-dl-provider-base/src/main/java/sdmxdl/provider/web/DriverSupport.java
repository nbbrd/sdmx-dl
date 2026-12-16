/*
 * Copyright 2016 National Bank of Belgium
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
package sdmxdl.provider.web;

import static java.util.stream.Collectors.toList;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Properties;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.NonNull;
import nbbrd.io.text.BaseProperty;
import sdmxdl.Connection;
import sdmxdl.Languages;
import sdmxdl.format.design.ServiceSupport;
import sdmxdl.provider.Validator;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

/**
 * Standard {@link Driver} implementation for providers that supply their metadata and
 * connection behavior through configuration.
 * <p>
 * It validates that each source names this driver before delegating connection
 * creation, and exposes the configured connector's properties and default sources.
 * Use {@link Builder#connectorOf(RestClientFactory)} to configure a REST connector
 * with the standard lazy client, cache, series-limit and event decorations.
 */
@ServiceSupport
@lombok.Builder(toBuilder = true)
public final class DriverSupport implements Driver {

    @NonNull private final String id;

    @lombok.Builder.Default
    private final int rank = UNKNOWN_DRIVER_RANK;

    @NonNull private final ConnectionFactory connector;

    @lombok.Singular
    private final Collection<WebSource> sources;

    @lombok.NonNull @lombok.Builder.Default
    private final Predicate<Properties> availability = properties -> true;

    @lombok.Getter(value = AccessLevel.PRIVATE, lazy = true)
    private final Validator<WebSource> lazySourceValidator = WebValidators.onDriverId(id);

    /** Returns the configured service identifier. */
    @Override
    public @NonNull String getDriverId() {
        return id;
    }

    /** Returns the configured rank, or {@link Driver#UNKNOWN_DRIVER_RANK} by default. */
    @Override
    public int getDriverRank() {
        return rank;
    }

    /** Tests availability against the current system properties. */
    @Override
    public boolean isDriverAvailable() {
        return availability.test(System.getProperties());
    }

    /**
     * Validates the source's driver id and delegates connection creation.
     *
     * @param source source to connect to
     * @param languages preferred languages for returned metadata
     * @param context runtime networking, caching and listener configuration
     * @return the connection created by the configured connector
     * @throws IllegalArgumentException if the source is assigned to another driver
     * @throws IOException if connection setup fails
     */
    @Override
    public @NonNull Connection connect(
            @NonNull WebSource source, @NonNull Languages languages, @NonNull WebContext context) throws IOException {
        getLazySourceValidator().checkValidity(source);

        return connector.connect(source, languages, context);
    }

    /** Returns the sources registered by this driver. */
    @Override
    public @NonNull Collection<WebSource> getDefaultSources() {
        return sources;
    }

    /** Returns the property names supported by the configured connection factory. */
    @Override
    public @NonNull Collection<String> getDriverPropertyNames() {
        return connector.getConnectionProperties().stream()
                .map(BaseProperty::toString)
                .collect(toList());
    }

    public static final class Builder {

        /**
         * Configures a REST connection factory with lazy client creation and the
         * standard cache, maximum-series and event decorations.
         *
         * @param connectorFactory factory that creates the underlying REST client
         * @return this builder
         */
        public @NonNull Builder connectorOf(@NonNull RestClientFactory connectorFactory) {
            return connector(RestConnectionFactory.builder()
                    .laziness(true)
                    .factory(connectorFactory)
                    .decorations(DEFAULT_DECORATION_LIST)
                    .build());
        }

        private static final List<RestClientDecoration> DEFAULT_DECORATION_LIST = Arrays.asList(
                new CachedRestClientDecoration(), new MaxSeriesRestClientDecoration(), new EventRestClientDecoration());
    }
}
