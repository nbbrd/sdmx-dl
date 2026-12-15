import sdmxdl.ext.Persistence;
import sdmxdl.format.spreadsheet.SpreadsheetPersistences;

module sdmxdl.format.spreadsheet {
    requires static lombok;
    requires static nbbrd.design;
    requires static nbbrd.service;
    requires static org.jspecify;
    requires transitive sdmxdl.format.base;
    requires sdmxdl.format.csv;
    requires nbbrd.spreadsheet.api;

    exports sdmxdl.format.spreadsheet;

    provides Persistence.Batch with
            SpreadsheetPersistences;
}
