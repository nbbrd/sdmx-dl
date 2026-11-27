import sdmxdl.ext.Persistence;
import sdmxdl.format.csv.CsvPersistence;

module sdmxdl.format.csv {
    requires static lombok;
    requires static nbbrd.design;
    requires static nbbrd.service;
    requires static org.jspecify;
    requires transitive sdmxdl.format.base;
    requires transitive nbbrd.io.picocsv;

    exports sdmxdl.format.csv;

    provides Persistence with
            CsvPersistence;
}
