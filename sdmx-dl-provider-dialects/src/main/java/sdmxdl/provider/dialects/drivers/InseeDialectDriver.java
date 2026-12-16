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
package sdmxdl.provider.dialects.drivers;

import static sdmxdl.Confidentiality.PUBLIC;
import static sdmxdl.format.time.TimeFormats.IGNORE_ERROR;
import static sdmxdl.provider.SdmxFix.Category.*;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.NonNull;
import nbbrd.design.DirectImpl;
import nbbrd.design.ThreadSafe;
import nbbrd.design.VisibleForTesting;
import nbbrd.io.FileParser;
import nbbrd.io.Resource;
import nbbrd.io.function.IOFunction;
import nbbrd.io.function.IOSupplier;
import nbbrd.io.http.UriQueryBuilder;
import nbbrd.io.net.MediaType;
import nbbrd.io.text.BaseProperty;
import nbbrd.io.text.BooleanProperty;
import nbbrd.io.text.Parser;
import nbbrd.service.ServiceProvider;
import sdmxdl.*;
import sdmxdl.format.DataCursor;
import sdmxdl.format.ObsParser;
import sdmxdl.format.design.PropertyDefinition;
import sdmxdl.format.time.ObservationalTimePeriod;
import sdmxdl.format.time.StandardReportingFormat;
import sdmxdl.format.time.TimeFormats;
import sdmxdl.format.xml.XmlMediaTypes;
import sdmxdl.provider.HasMarker;
import sdmxdl.provider.PropertiesSupport;
import sdmxdl.provider.SdmxFix;
import sdmxdl.provider.ri.drivers.RiRestClient;
import sdmxdl.provider.ri.drivers.RiRestParsers;
import sdmxdl.provider.ri.drivers.RiRestParsersDecorator;
import sdmxdl.provider.ri.drivers.Sdmx21RestParsers;
import sdmxdl.provider.ri.drivers.Sdmx21RestQueries;
import sdmxdl.provider.ri.http.HttpFactory;
import sdmxdl.provider.ri.http.HttpManager;
import sdmxdl.provider.web.DriverSupport;
import sdmxdl.provider.web.RestClient;
import sdmxdl.provider.web.RestClientDecorator;
import sdmxdl.provider.web.RestClientFactory;
import sdmxdl.web.WebSource;
import sdmxdl.web.spi.Driver;
import sdmxdl.web.spi.WebContext;

/**
 * @author Philippe Charles
 */
@DirectImpl
@ServiceProvider
public final class InseeDialectDriver implements Driver {

    private static final String DIALECTS_INSEE = "DIALECTS_INSEE";

    @lombok.experimental.Delegate
    private final DriverSupport support = DriverSupport.builder()
            .id(DIALECTS_INSEE)
            .rank(NATIVE_DRIVER_RANK)
            .connectorOf(new InseeRestClientFactory())
            .source(WebSource.builder()
                    .id("INSEE")
                    .name("en", "National Institute of Statistics and Economic Studies")
                    .name("fr", "Institut national de la statistique et des études économiques")
                    .driver(DIALECTS_INSEE)
                    .confidentiality(PUBLIC)
                    .iconOf("sdmx-dl:icon/INSEE")
                    .endpointOf("https://bdm.insee.fr/series/sdmx")
                    .websiteOf("https://www.insee.fr/fr/statistiques")
                    .monitorOf("upptime:/nbbrd/sdmx-upptime/INSEE")
                    .monitorWebsiteOf("https://nbbrd.github.io/sdmx-upptime/history/insee")
                    .propertyOf(NO_COMMA_ENCODING_PROPERTY, true)
                    .build())
            .build();

    @SdmxFix(
            id = 4,
            category = CONTENT,
            cause = "Some codes are missing in dsd even when requested with 'references=children'")
    private static Dimension fixDimensionCodes(Dimension dimension, IOFunction<CodelistRef, Codelist> codelistProvider)
            throws IOException {
        Codelist codelist = dimension.getCodelist();
        return codelist.getCodes().isEmpty()
                ? dimension.toBuilder()
                        .codelist(codelistProvider.applyWithIO(codelist.getRef()))
                        .build()
                : dimension;
    }

    @SdmxFix(id = 5, category = MEDIA_TYPE, cause = "Default media type is compact instead of generic")
    private static final MediaType DATA_TYPE = XmlMediaTypes.STRUCTURE_SPECIFIC_DATA_21;

    @SdmxFix(id = 6, category = QUERY, cause = "Since October 2025, encoded comma in URL triggers HTTP 500 error")
    @PropertyDefinition
    public static final BooleanProperty NO_COMMA_ENCODING_PROPERTY =
            BooleanProperty.of(DRIVER_PROPERTY_PREFIX + ".noCommaEncoding", false);

    @SdmxFix(
            id = 7,
            category = CONTENT,
            cause = "Third-party flows (IMF, OECD) reference codelists that the service does not provide")
    private static boolean isOwnFlow(Flow flow) {
        return INSEE_AGENCY.equals(flow.getRef().getAgency());
    }

    private static final String INSEE_AGENCY = "FR1";

    @ThreadSafe
    @DirectImpl
    private static final class InseeRestClientFactory implements RestClientFactory {

        private final HttpFactory httpFactory = HttpManager.getHttpFactory();

        @Override
        public @NonNull List<BaseProperty> getClientProperties() {
            return PropertiesSupport.merge(httpFactory.getHttpClientProperties(), NO_COMMA_ENCODING_PROPERTY);
        }

        @Override
        public @NonNull RestClient createClient(@NonNull WebSource source, @NonNull WebContext context) {
            return new InseeRestClientDecorator(RiRestClient.builder()
                    .marker(HasMarker.of(source))
                    .endpoint(source.getEndpoint())
                    .obsFactory(OBS_FACTORY)
                    .httpClient(httpFactory.createHttpClient(source, context))
                    .queries(
                            NO_COMMA_ENCODING_PROPERTY.get(source.getProperties())
                                    ? InseeRestQueries.NO_COMMA_ENCODING
                                    : InseeRestQueries.DEFAULT)
                    .parsers(InseeRestParsers.INSTANCE)
                    .supportedFeatures(EnumSet.of(
                            Feature.DATA_QUERY_ALL_KEYWORD,
                            Feature.DATA_QUERY_DETAIL,
                            Feature.DATA_QUERY_TIME_RANGE,
                            Feature.DATA_QUERY_OBS_COUNT))
                    .build());
        }
    }

    @VisibleForTesting
    @lombok.RequiredArgsConstructor
    static final class InseeRestClientDecorator implements RestClientDecorator {

        @lombok.Getter
        @lombok.NonNull private final RestClient decorated;

        @Override
        public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
            return decorated.getFlows(languages).stream()
                    .filter(InseeDialectDriver::isOwnFlow)
                    .collect(Collectors.toList());
        }

        @Override
        public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages)
                throws IOException {
            Structure dsd = decorated.getStructure(ref, languages);
            Structure.Builder result = dsd.toBuilder().clearDimensions();
            for (Dimension dimension : dsd.getDimensions()) {
                result.dimension(fixDimensionCodes(dimension, codelist -> decorated.getCodelist(codelist, languages)));
            }
            return result.build();
        }
    }

    private static final class InseeRestQueries extends Sdmx21RestQueries {

        public static final InseeRestQueries DEFAULT = new InseeRestQueries(false);
        public static final InseeRestQueries NO_COMMA_ENCODING = new InseeRestQueries(true);

        private final boolean noCommaEncoding;

        private InseeRestQueries(boolean noCommaEncoding) {
            super(false);
            this.noCommaEncoding = noCommaEncoding;
        }

        @Override
        protected UriQueryBuilder onData(
                URI endpoint, String resourcePath, FlowRef flowRef, Key key, String providerRef) {
            UriQueryBuilder result = super.onData(endpoint, resourcePath, flowRef, key, providerRef);
            if (noCommaEncoding) {
                String fixedURL = result.toString().replace("%2C", ",");
                try {
                    return UriQueryBuilder.of(URI.create(fixedURL));
                } catch (IllegalArgumentException e) {
                    return result;
                }
            }
            return result;
        }
    }

    @VisibleForTesting
    static final class InseeRestParsers implements RiRestParsersDecorator {

        public static final InseeRestParsers INSTANCE = new InseeRestParsers();

        @Override
        public @NonNull RiRestParsers getDecorated() {
            return Sdmx21RestParsers.DEFAULT;
        }

        @Override
        public @NonNull FileParser<DataCursor> getDataParser(
                @NonNull MediaType mediaType, @NonNull Structure dsd, @NonNull Supplier<ObsParser> dataFactory) {
            FileParser<DataCursor> delegate = getDecorated().getDataParser(DATA_TYPE, dsd, dataFactory);
            return new FileParser<DataCursor>() {
                @Override
                public @NonNull DataCursor parseStream(@NonNull IOSupplier<? extends InputStream> source)
                        throws IOException {
                    return delegate.parseStream(() -> checkErrorMessage(source.getWithIO()));
                }

                @Override
                public @NonNull DataCursor parseStream(@NonNull InputStream resource) throws IOException {
                    return delegate.parseStream(checkErrorMessage(resource));
                }
            };
        }
    }

    @SdmxFix(id = 8, category = CONTENT, cause = "Some errors are returned as an SDMX error message with HTTP 200")
    @VisibleForTesting
    static BufferedInputStream checkErrorMessage(InputStream stream) throws IOException {
        BufferedInputStream result = new BufferedInputStream(stream);
        result.mark(ERROR_PEEK_SIZE);
        byte[] head = new byte[ERROR_PEEK_SIZE];
        int length = 0;
        int n;
        while (length < head.length && (n = result.read(head, length, head.length - length)) != -1) {
            length += n;
        }
        result.reset();
        if (!ERROR_ROOT
                .matcher(new String(head, 0, length, StandardCharsets.UTF_8))
                .find()) {
            return result;
        }
        try (InputStream ignore = result) {
            String body = new String(Resource.readAllBytes(result), StandardCharsets.UTF_8);
            Matcher code = ERROR_CODE.matcher(body);
            Matcher text = ERROR_TEXT.matcher(body);
            throw new IOException("SDMX error"
                    + (code.find() ? " " + code.group(1) : "")
                    + (text.find() ? ": " + text.group(1).trim() : ""));
        }
    }

    private static final int ERROR_PEEK_SIZE = 1024;
    private static final Pattern ERROR_ROOT = Pattern.compile("<(?:[\\w-]+:)?Error[\\s>]");
    private static final Pattern ERROR_CODE = Pattern.compile("<(?:[\\w-]+:)?ErrorMessage[^>]*\\scode=\"([^\"]*)\"");
    private static final Pattern ERROR_TEXT = Pattern.compile("<(?:[\\w-]+:)?Text[^>]*>([^<]*)<");

    @VisibleForTesting
    static final StandardReportingFormat REPORTING_TWO_MONTH = StandardReportingFormat.builder()
            .indicator('B')
            .duration(Duration.parse("P2M"))
            .limitPerYear(6)
            .build();

    @VisibleForTesting
    static final Parser<ObservationalTimePeriod> EXTENDED_TIME_PARSER = TimeFormats.getObservationalTimePeriod(
                    IGNORE_ERROR)
            .orElse(TimeFormats.onReportingFormat(REPORTING_TWO_MONTH, IGNORE_ERROR));

    private static final Supplier<ObsParser> OBS_FACTORY = () -> new ObsParser(EXTENDED_TIME_PARSER, Parser.onDouble());
}
