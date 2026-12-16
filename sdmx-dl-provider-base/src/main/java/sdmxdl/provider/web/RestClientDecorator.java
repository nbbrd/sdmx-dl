package sdmxdl.provider.web;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import lombok.NonNull;
import nbbrd.design.NotThreadSafe;
import sdmxdl.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.Marker;

@NotThreadSafe
public interface RestClientDecorator extends RestClient, ClientDecorator {

    @Override
    @NonNull RestClient getDecorated();

    @Override
    default @NonNull Marker getMarker() {
        return getDecorated().getMarker();
    }

    @Override
    default @NonNull List<Flow> getFlows(@NonNull Languages languages) throws IOException {
        return getDecorated().getFlows(languages);
    }

    @Override
    default @NonNull Structure getStructure(@NonNull StructureRef ref, @NonNull Languages languages)
            throws IOException {
        return getDecorated().getStructure(ref, languages);
    }

    @Override
    default @NonNull Stream<Series> getData(@NonNull DataRef ref, @NonNull Structure dsd, @NonNull Languages languages)
            throws IOException {
        return getDecorated().getData(ref, dsd, languages);
    }

    @Override
    default @NonNull Codelist getCodelist(@NonNull CodelistRef ref, @NonNull Languages languages) throws IOException {
        return getDecorated().getCodelist(ref, languages);
    }

    @Override
    default @NonNull Set<Feature> getSupportedFeatures() throws IOException {
        return getDecorated().getSupportedFeatures();
    }

    @Override
    default @NonNull Optional<URI> testClient(@NonNull Languages languages) throws IOException {
        return getDecorated().testClient(languages);
    }

    @Override
    default boolean isTrailingWildcardsSupported() throws IOException {
        return getDecorated().isTrailingWildcardsSupported();
    }
}
