/*
 * Copyright 2017 National Bank of Belgium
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

import static sdmxdl.provider.SdmxFix.Category.QUERY;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.io.text.BaseProperty;
import nbbrd.service.ServiceProvider;
import sdmxdl.Feature;
import sdmxdl.provider.HasMarker;
import sdmxdl.provider.SdmxFix;
import sdmxdl.provider.ri.drivers.RiRestClient;
import sdmxdl.provider.ri.http.HttpFactory;
import sdmxdl.provider.ri.http.HttpManager;
import sdmxdl.provider.web.DriverSupport;
import sdmxdl.provider.web.RestClient;
import sdmxdl.provider.web.RestClientFactory;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

/**
 * @author Philippe Charles
 */
@DirectImpl
@ServiceProvider
public final class DotStatDialectDriver implements Driver {

    private static final String DIALECTS_DOTSTAT = "DIALECTS_DOTSTAT";

    @lombok.experimental.Delegate
    private final DriverSupport support = DriverSupport.builder()
            .id(DIALECTS_DOTSTAT)
            .rank(NATIVE_DRIVER_RANK)
            .connectorOf(new DotStatRestClientFactory())
            .build();

    @ThreadSafe
    @DirectImpl
    private static final class DotStatRestClientFactory implements RestClientFactory {

        private final HttpFactory httpFactory = HttpManager.getHttpFactory();

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return httpFactory.getHttpClientProperties();
        }

        @Override
        public @NonNull RestClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return RiRestClient.builder()
                    .marker(HasMarker.of(source))
                    .endpoint(source.getEndpoint())
                    .httpClient(httpFactory.createHttpClient(source, context))
                    .queries(DotStatRestQueries.DEFAULT)
                    .parsers(DotStatRestParsers.DEFAULT)
                    .supportedFeatures(DOTSTAT_FEATURES)
                    .build();
        }
    }

    @SdmxFix(id = 1, category = QUERY, cause = "Data detail parameter not supported")
    private static final Set<Feature> DOTSTAT_FEATURES = EnumSet.of(Feature.DATA_QUERY_ALL_KEYWORD);
}
