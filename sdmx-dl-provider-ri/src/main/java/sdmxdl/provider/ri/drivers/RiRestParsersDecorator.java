package sdmxdl.provider.ri.drivers;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.NonNull;
import nbbrd.io.FileParser;
import nbbrd.io.net.MediaType;
import sdmxdl.*;
import sdmxdl.format.DataCursor;
import sdmxdl.format.ObsParser;

public interface RiRestParsersDecorator extends RiRestParsers {

    @NonNull RiRestParsers getDecorated();

    @Override
    default @NonNull List<MediaType> getFlowsTypes() {
        return getDecorated().getFlowsTypes();
    }

    @Override
    default @NonNull FileParser<List<Flow>> getFlowsParser(@NonNull MediaType mediaType, @NonNull Languages langs) {
        return getDecorated().getFlowsParser(mediaType, langs);
    }

    @Override
    default @NonNull List<MediaType> getStructureTypes() {
        return getDecorated().getStructureTypes();
    }

    @Override
    default @NonNull FileParser<Optional<Structure>> getStructureParser(
            @NonNull MediaType mediaType, @NonNull Languages langs, @NonNull StructureRef ref) {
        return getDecorated().getStructureParser(mediaType, langs, ref);
    }

    @Override
    default @NonNull List<MediaType> getDataTypes() {
        return getDecorated().getDataTypes();
    }

    @Override
    default @NonNull FileParser<DataCursor> getDataParser(
            @NonNull MediaType mediaType, @NonNull Structure dsd, @NonNull Supplier<ObsParser> dataFactory) {
        return getDecorated().getDataParser(mediaType, dsd, dataFactory);
    }

    @Override
    default @NonNull List<MediaType> getCodelistTypes() {
        return getDecorated().getCodelistTypes();
    }

    @Override
    default @NonNull FileParser<Optional<Codelist>> getCodelistParser(
            @NonNull MediaType mediaType, @NonNull Languages langs, @NonNull CodelistRef ref) {
        return getDecorated().getCodelistParser(mediaType, langs, ref);
    }
}
