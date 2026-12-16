/*
 * Copyright 2018 National Bank of Belgium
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
package sdmxdl.provider.ri.drivers;

import static sdmxdl.provider.CommonSdmxExceptions.missingCodelist;
import static sdmxdl.provider.CommonSdmxExceptions.missingStructure;
import static sdmxdl.provider.web.RestErrorMapping.CLIENT_NO_RESULTS_FOUND;

import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.io.http.HttpClient;
import nbbrd.io.http.HttpRequest;
import nbbrd.io.http.HttpResponse;
import nbbrd.io.http.ext.ThrowingStatusException;
import sdmxdl.*;
import sdmxdl.format.ObsParser;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import sdmxdl.provider.ri.http.HttpManager;
import sdmxdl.provider.web.RestClient;
import sdmxdl.web.HttpStatusException;

/**
 * @author Philippe Charles
 */
@lombok.Builder
public final class RiRestClient implements RestClient {

    @lombok.Getter
    @NonNull private final Marker marker;

    @NonNull private final URI endpoint;

    @lombok.Builder.Default
    @NonNull private final Supplier<ObsParser> obsFactory = ObsParser::newDefault;

    @NonNull private final HttpClient httpClient;

    @lombok.Builder.Default
    @NonNull private final RiRestQueries queries = Sdmx21RestQueries.DEFAULT;

    @lombok.Builder.Default
    @NonNull private final RiRestParsers parsers = Sdmx21RestParsers.DEFAULT;

    @lombok.Builder.Default
    @NonNull private final RiRestErrors errors = Sdmx21RestErrors.DEFAULT;

    @NonNull private final Set<Feature> supportedFeatures;

    @lombok.Builder.Default
    private final boolean trailingWildcardsSupported = false;

    @Override
    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpManager.newHttpRequest(getFlowsQuery(), parsers.getFlowsTypes(), languages);
        try (HttpResponse response = httpClient.send(request)) {
            return parsers.getFlowsParser(response.getContentType(), languages).parseStream(response::getBody);
        } catch (ThrowingStatusException ex) {
            if (errors.getFlowsError(ex) == CLIENT_NO_RESULTS_FOUND) {
                return Collections.emptyList();
            }
            throw ex;
        }
    }

    @Override
    public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) throws IOException {
        HttpRequest request =
                HttpManager.newHttpRequest(getStructureQuery(ref), parsers.getStructureTypes(), languages);
        try (HttpResponse response = httpClient.send(request)) {
            return parsers.getStructureParser(response.getContentType(), languages, ref)
                    .parseStream(response::getBody)
                    .orElseThrow(() -> missingStructure(this, ref));
        } catch (ThrowingStatusException ex) {
            if (errors.getStructureError(ex) == CLIENT_NO_RESULTS_FOUND) {
                throw missingStructure(this, ref);
            }
            throw ex;
        }
    }

    @Override
    public @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages)
            throws IOException {
        HttpRequest request =
                HttpManager.newHttpRequest(getDataQuery(ref, dsd.getRef()), parsers.getDataTypes(), languages);
        try {
            HttpResponse response = httpClient.send(request);
            return parsers.getDataParser(response.getContentType(), dsd, obsFactory)
                    .parseStream(response::asDisconnectingInputStream)
                    .asCloseableStream();
        } catch (ThrowingStatusException ex) {
            if (errors.getDataError(ex) == CLIENT_NO_RESULTS_FOUND) {
                return Stream.empty();
            }
            throw ex;
        }
    }

    @Override
    public @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages) throws IOException {
        HttpRequest request = HttpManager.newHttpRequest(getCodelistQuery(ref), parsers.getCodelistTypes(), languages);
        try (HttpResponse response = httpClient.send(request)) {
            return parsers.getCodelistParser(response.getContentType(), languages, ref)
                    .parseStream(response::getBody)
                    .orElseThrow(() -> missingCodelist(this, ref));
        } catch (ThrowingStatusException ex) {
            if (errors.getCodelistError(ex) == CLIENT_NO_RESULTS_FOUND) {
                throw missingCodelist(this, ref);
            }
            throw ex;
        }
    }

    @Override
    public @NonNull Set<Feature> getSupportedFeatures() {
        return supportedFeatures;
    }

    @Override
    public boolean isTrailingWildcardsSupported() {
        return trailingWildcardsSupported;
    }

    @NonNull @Override
    public Optional<URI> testClient(@NonNull Languages languages) throws IOException {
        HttpRequest request = HttpManager.newHttpRequest(getFlowsQuery(), parsers.getFlowsTypes(), languages);
        try (HttpResponse ignore = httpClient.send(request)) {
            return Optional.of(request.getQuery());
        } catch (ThrowingStatusException ex) {
            if (errors.getFlowsError(ex) == CLIENT_NO_RESULTS_FOUND) {
                return Optional.of(request.getQuery());
            }
            throw new HttpStatusException(ex.getResponseCode(), request.getQuery(), ex);
        }
    }

    @NonNull private URI getFlowsQuery() throws IOException {
        try {
            return queries.getFlowsQuery(endpoint).build();
        } catch (IllegalArgumentException e) {
            throw new IOException(e);
        }
    }

    @NonNull private URI getStructureQuery(@NonNull StructureRef ref) throws IOException {
        try {
            return queries.getStructureQuery(endpoint, ref).build();
        } catch (IllegalArgumentException e) {
            throw new IOException(e);
        }
    }

    @NonNull private URI getDataQuery(@NonNull DataRef ref, @NonNull StructureRef dsdRef) throws IOException {
        try {
            return queries.getDataQuery(endpoint, ref, dsdRef).build();
        } catch (IllegalArgumentException e) {
            throw new IOException(e);
        }
    }

    @NonNull private URI getCodelistQuery(@NonNull CodelistRef ref) throws IOException {
        try {
            return queries.getCodelistQuery(endpoint, ref).build();
        } catch (IllegalArgumentException e) {
            throw new IOException(e);
        }
    }
}
