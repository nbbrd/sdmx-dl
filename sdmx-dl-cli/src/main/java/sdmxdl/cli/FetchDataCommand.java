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
package sdmxdl.cli;

import static java.util.Collections.singletonMap;
import static sdmxdl.format.csv.CsvPersistence.IGNORE_HEADER_PROPERTY;

import internal.sdmxdl.cli.ExportFormatOptions;
import internal.sdmxdl.cli.SeriesPagingOptions;
import internal.sdmxdl.cli.WebFilterOptions;
import internal.sdmxdl.cli.WebKeyOptions;
import internal.sdmxdl.cli.ext.RFC4180OutputOptions;
import java.io.Writer;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import sdmxdl.*;
import sdmxdl.format.csv.CsvPersistence;
import sdmxdl.web.SdmxWebManager;

/**
 * @author Philippe Charles
 */
@CommandLine.Command(name = "data")
@SuppressWarnings("FieldMayBeFinal")
public final class FetchDataCommand implements Callable<Void> {

    @CommandLine.Mixin
    private WebKeyOptions web;

    @CommandLine.Mixin
    private final WebFilterOptions filter = new WebFilterOptions();

    @CommandLine.Mixin
    private final RFC4180OutputOptions csv = new RFC4180OutputOptions();

    @CommandLine.Mixin
    private final SeriesPagingOptions paging = new SeriesPagingOptions();

    @CommandLine.Mixin
    private final ExportFormatOptions export = new ExportFormatOptions();

    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

    @Override
    public Void call() throws Exception {
        SdmxWebManager manager = web.loadManager();
        Provider<?> provider = manager.usingName(web.getSource());
        MetaSet meta = provider.getMeta(MetaRequest.builder()
                .database(web.getDatabase())
                .flow(web.getFlow())
                .languages(web.getLangs())
                .build());
        DataSet dataSet = provider.getData(getRequest());
        if (export.isExporting()) {
            export.export(csv, manager, meta, dataSet.sortedByKey());
        } else {
            boolean ignoreHeader = csv.isAppending();
            try (Writer output = csv.newCharWriter()) {
                new CsvPersistence()
                        .getDataFormatter(
                                meta, singletonMap(IGNORE_HEADER_PROPERTY.getKey(), Boolean.toString(ignoreHeader)))
                        .formatWriter(dataSet, output);
            }
        }
        paging.reportTotal(spec, dataSet);
        return null;
    }

    private DataRequest getRequest() {
        return paging.configure(DataRequest.builder())
                .database(web.getDatabase())
                .flow(web.getFlow())
                .key(web.getKey())
                .languages(web.getLangs())
                .detail(Detail.FULL)
                .startPeriodOf(filter.getStartPeriod())
                .endPeriodOf(filter.getEndPeriod())
                .firstNObservations(filter.getFirstNObservations())
                .lastNObservations(filter.getLastNObservations())
                .build();
    }
}
