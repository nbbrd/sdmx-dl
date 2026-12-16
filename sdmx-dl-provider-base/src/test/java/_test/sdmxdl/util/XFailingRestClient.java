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
package _test.sdmxdl.util;

import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;
import sdmxdl.provider.web.RestClient;

/**
 * @author Philippe Charles
 */
@SuppressWarnings("DataFlowIssue")
public enum XFailingRestClient implements RestClient {
    TEST_EXPECTED {
        @Override
        public @NonNull Marker getMarker() {
            return Marker.parse("");
        }

        @Override
        public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
            throw new CustomIOException();
        }

        @Override
        public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages)
                throws IOException {
            throw new CustomIOException();
        }

        @Override
        public @NonNull Stream<Series> getData(
                @NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages) throws IOException {
            throw new CustomIOException();
        }

        @Override
        public @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages)
                throws IOException {
            throw new CustomIOException();
        }

        @Override
        public @NonNull Set<Feature> getSupportedFeatures() throws IOException {
            throw new CustomIOException();
        }

        @NonNull @Override
        public Optional<URI> testClient(@NonNull Languages languages) throws IOException {
            throw new CustomIOException();
        }
    },
    TEST_UNEXPECTED {
        @Override
        public @NonNull Marker getMarker() {
            throw new CustomRuntimeException();
        }

        @Override
        public @NonNull List<Flow> getFlows(@NonNull Languages languages) {
            throw new CustomRuntimeException();
        }

        @Override
        public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) {
            throw new CustomRuntimeException();
        }

        @Override
        public @NonNull Stream<Series> getData(
                @NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages) {
            throw new CustomRuntimeException();
        }

        @Override
        public @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages) {
            throw new CustomRuntimeException();
        }

        @Override
        public @NonNull Set<Feature> getSupportedFeatures() throws IOException {
            throw new CustomRuntimeException();
        }

        @NonNull @Override
        public Optional<URI> testClient(@NonNull Languages languages) {
            throw new CustomRuntimeException();
        }
    },
    TEST_NULL {
        @Override
        public @NonNull Marker getMarker() {
            return null;
        }

        @Override
        public @NonNull List<Flow> getFlows(@NonNull Languages languages) {
            return null;
        }

        @Override
        public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) {
            return null;
        }

        @Override
        public @NonNull Stream<Series> getData(
                @NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages) {
            return null;
        }

        @Override
        public @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages) {
            return null;
        }

        @Override
        public @NonNull Set<Feature> getSupportedFeatures() {
            return Collections.emptySet();
        }

        @NonNull @Override
        public Optional<URI> testClient(@NonNull Languages languages) {
            return Optional.empty();
        }
    };

    @Override
    public boolean isTrailingWildcardsSupported() {
        return false;
    }

    private static final class CustomIOException extends IOException {}

    private static final class CustomRuntimeException extends RuntimeException {}
}
