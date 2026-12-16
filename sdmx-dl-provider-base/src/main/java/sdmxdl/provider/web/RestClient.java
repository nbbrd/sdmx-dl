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
package sdmxdl.provider.web;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.provider.DataRef;

/**
 * @author Philippe Charles
 */
public interface RestClient extends Client {

    @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException;

    @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) throws IOException;

    @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages)
            throws IOException;

    @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages) throws IOException;

    @NonNull Set<Feature> getSupportedFeatures() throws IOException;

    @NonNull Optional<URI> testClient(@NonNull Languages languages) throws IOException;

    /**
     * Checks if the data query accepts keys ending with several wildcards (e.g. "A.." or "."),
     * in which case these keys are sent as is instead of being rewritten.
     *
     * @return true if trailing wildcards are supported, false otherwise
     * @throws IOException if the client cannot be created
     */
    boolean isTrailingWildcardsSupported() throws IOException;
}
