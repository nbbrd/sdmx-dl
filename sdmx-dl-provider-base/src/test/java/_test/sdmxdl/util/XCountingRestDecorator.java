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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import lombok.NonNull;
import sdmxdl.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.web.RestClient;
import sdmxdl.provider.web.RestClientDecorator;

/**
 * @author Philippe Charles
 */
@lombok.RequiredArgsConstructor(staticName = "of")
public final class XCountingRestDecorator implements RestClientDecorator {

    @lombok.Getter
    @lombok.NonNull private final RestClient decorated;

    @lombok.NonNull private final AtomicInteger count;

    @Override
    public @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        count.incrementAndGet();
        return decorated.getFlows(languages);
    }

    @Override
    public @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages) throws IOException {
        count.incrementAndGet();
        return decorated.getStructure(ref, languages);
    }

    @Override
    public @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages)
            throws IOException {
        count.incrementAndGet();
        return decorated.getData(ref, dsd, languages);
    }

    @Override
    public @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages) throws IOException {
        count.incrementAndGet();
        return decorated.getCodelist(ref, languages);
    }
}
