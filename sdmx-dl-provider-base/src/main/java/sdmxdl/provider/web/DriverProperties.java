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

import static java.util.stream.Collectors.joining;
import static sdmxdl.web.spi.Driver.DRIVER_PROPERTY_PREFIX;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.MightBePromoted;
import nbbrd.io.text.*;
import sdmxdl.About;
import sdmxdl.format.design.PropertyDefinition;

/**
 * @author Philippe Charles
 */
@lombok.experimental.UtilityClass
public class DriverProperties {

    /**
     * Defines the timeout value (in milliseconds) to be used when opening a
     * URL connection. A timeout of zero is interpreted as an infinite timeout.
     * Default value is 2 minutes.
     */
    @PropertyDefinition
    public static final IntProperty CONNECT_TIMEOUT_PROPERTY =
            IntProperty.of(DRIVER_PROPERTY_PREFIX + ".connectTimeout", (int) TimeUnit.MINUTES.toMillis(2));

    /**
     * Defines the timeout value (in milliseconds) to be used when reading an
     * input stream from a URL connection. A timeout of zero is interpreted as
     * an infinite timeout. Default value is 2 minutes.
     */
    @PropertyDefinition
    public static final IntProperty READ_TIMEOUT_PROPERTY =
            IntProperty.of(DRIVER_PROPERTY_PREFIX + ".readTimeout", (int) TimeUnit.MINUTES.toMillis(2));

    /**
     * Defines the duration (in milliseconds) of metadata storage in the cache,
     * such as flows, structures and series keys.
     * A duration of zero disables metadata caching. Default value is 3 hours.
     */
    @PropertyDefinition
    public static final LongProperty CACHE_META_TTL_PROPERTY =
            LongProperty.of(DRIVER_PROPERTY_PREFIX + ".cacheMetaTtl", TimeUnit.HOURS.toMillis(3));

    /**
     * Defines the duration (in milliseconds) of data storage in the cache.
     * Data is stored on disk only and is kept separately from metadata,
     * so this duration is independent of {@link #CACHE_META_TTL_PROPERTY}.
     * A duration of zero disables data caching. Default value is 5 minutes.
     */
    @PropertyDefinition
    public static final LongProperty CACHE_DATA_TTL_PROPERTY =
            LongProperty.of(DRIVER_PROPERTY_PREFIX + ".cacheDataTtl", TimeUnit.MINUTES.toMillis(5));

    /**
     * Defines the max number of series that a data request can receive from a source. This
     * limit is intended to fail fast instead of exhausting memory on huge flows. It is resolved
     * from the source properties, then the system properties, then the environment variables.
     * A value of zero or less disables the limit. Default value is 500000.
     */
    @PropertyDefinition
    public static final IntProperty MAX_SERIES_PROPERTY =
            IntProperty.of(DRIVER_PROPERTY_PREFIX + ".maxSeries", 500_000);

    /**
     * Defines the max number of redirects to be followed by HTTP client. This
     * limit is intended to prevent infinite loop. Default value is 5.
     */
    @PropertyDefinition
    public static final IntProperty MAX_REDIRECTS_PROPERTY =
            IntProperty.of(DRIVER_PROPERTY_PREFIX + ".maxRedirects", 5);

    /**
     * Defines if detail query is supported. Default value is false.
     */
    @PropertyDefinition
    public static final BooleanProperty DETAIL_SUPPORTED_PROPERTY =
            BooleanProperty.of(DRIVER_PROPERTY_PREFIX + ".detailSupported", false);

    /**
     * Defines if trailing slash is required in queries. Default value is false.
     */
    @PropertyDefinition
    public static final BooleanProperty TRAILING_SLASH_PROPERTY =
            BooleanProperty.of(DRIVER_PROPERTY_PREFIX + ".trailingSlash", false);

    /**
     * Defines if time range query (startPeriod/endPeriod) is supported. Default value is true.
     * If false, the time range is applied on the client side.
     */
    @PropertyDefinition
    public static final BooleanProperty TIME_RANGE_SUPPORTED_PROPERTY =
            BooleanProperty.of(DRIVER_PROPERTY_PREFIX + ".timeRangeSupported", true);

    /**
     * Defines if observation count query (firstNObservations/lastNObservations) is supported. Default value is true.
     * If false, the observation count is applied on the client side.
     */
    @PropertyDefinition
    public static final BooleanProperty OBS_COUNT_SUPPORTED_PROPERTY =
            BooleanProperty.of(DRIVER_PROPERTY_PREFIX + ".obsCountSupported", true);

    /**
     * Defines which authentication scheme should be used. Default value is blank for no authentication.
     */
    @PropertyDefinition
    public static final Property<String> AUTH_SCHEME_PROPERTY =
            Property.of(DRIVER_PROPERTY_PREFIX + ".authScheme", "", Parser.onString(), Formatter.onString());

    /**
     * Defines the user-agent request header. Default value is library name and version.
     */
    @PropertyDefinition
    public static final Property<String> USER_AGENT_PROPERTY = Property.of(
            DRIVER_PROPERTY_PREFIX + ".userAgent",
            About.NAME + "/" + About.VERSION,
            Parser.onString(),
            Formatter.onString());

    public static @NonNull Property<List<String>> commaSeparatedProperty(
            @NonNull String key, @NonNull List<String> defaultValue) {
        return Property.of(
                key,
                defaultValue,
                Parser.onStringList(DriverProperties::split),
                Formatter.onStringList(DriverProperties::join));
    }

    @MightBePromoted
    private static @NonNull Stream<String> split(@NonNull CharSequence text) {
        return Stream.of(text.toString().split(",", -1));
    }

    @MightBePromoted
    private static @NonNull String join(@NonNull Stream<CharSequence> stream) {
        return stream.collect(joining(","));
    }
}
