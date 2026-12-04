/*
 * Copyright 2015 National Bank of Belgium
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
package sdmxdl;

import static java.util.stream.Collectors.toList;

import internal.sdmxdl.SearchIndexCache;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import lombok.NonNull;
import nbbrd.design.SealedType;
import nbbrd.design.ThreadSafe;
import org.jspecify.annotations.Nullable;
import sdmxdl.ext.FileFormatInfo;
import sdmxdl.ext.Persistence;
import sdmxdl.file.SdmxFileManager;
import sdmxdl.web.SdmxWebManager;
import sdmxdl.web.spi.SearchScoringProvider;

/**
 * @author Philippe Charles
 */
@SealedType({SdmxFileManager.class, SdmxWebManager.class})
@ThreadSafe
public abstract class SdmxManager<SOURCE extends Source> {

    final SearchIndexCache searchIndexCache = new SearchIndexCache();

    public final @NonNull Provider<SOURCE> using(@NonNull SOURCE source) {
        return new Provider<>(this, source);
    }

    public abstract @NonNull Connection getConnection(@NonNull SOURCE source, @NonNull Languages languages)
            throws IOException;

    public abstract @Nullable Function<? super SOURCE, EventListener> getOnEvent();

    public abstract @Nullable Function<? super SOURCE, ErrorListener> getOnError();

    public abstract @NonNull List<Persistence> getPersistences();

    /**
     * Gets the scoring providers used to rank search results.
     *
     * <p>When empty, the built-in BM25 and trigram scorers are used.
     *
     * @return a non-null list of scoring providers
     */
    public abstract @NonNull List<SearchScoringProvider> getScoringProviders();

    /**
     * Gets the persistences that can format data sets, used as export formats.
     *
     * @return a non-null list of persistences, sorted like {@link #getPersistences()}
     * @see Provider#exportData(DataRequest, String, java.io.OutputStream)
     */
    public final @NonNull List<Persistence> getExportPersistences() {
        return getPersistences().stream()
                .filter(SdmxManager::isExportPersistence)
                .collect(toList());
    }

    /**
     * Gets the export persistence of a format.
     *
     * @param format the id of an export format, ignoring case (e.g. {@code csv})
     * @return a non-null persistence
     * @throws IllegalArgumentException if the format is unknown
     * @see #getExportPersistences()
     */
    public final @NonNull Persistence getExportPersistence(@NonNull String format) throws IllegalArgumentException {
        List<Persistence> exportPersistences = getExportPersistences();
        return exportPersistences.stream()
                .filter(persistence -> persistence.getPersistenceId().equalsIgnoreCase(format))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown export format: '" + format
                        + "', expecting one of "
                        + exportPersistences.stream()
                                .map(SdmxManager::getExportFormatId)
                                .collect(toList())));
    }

    /**
     * Gets the id of the export format of a persistence.
     *
     * @param persistence a non-null persistence
     * @return the lower-case id of the persistence
     */
    public static @NonNull String getExportFormatId(@NonNull Persistence persistence) {
        return persistence.getPersistenceId().toLowerCase(Locale.ROOT);
    }

    /**
     * Gets the info about the exported content of a persistence.
     *
     * @param persistence a non-null persistence
     * @return the info if the persistence can format data sets, {@code null} otherwise
     */
    public static @Nullable FileFormatInfo getExportInfoOrNull(@NonNull Persistence persistence) {
        FileFormatInfo result = persistence.getFormatInfos().get(DataSet.class);
        return result != null && result.isFormattingSupported() ? result : null;
    }

    private static boolean isExportPersistence(Persistence persistence) {
        return getExportInfoOrNull(persistence) != null;
    }
}
