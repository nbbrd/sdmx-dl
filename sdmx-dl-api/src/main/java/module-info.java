import sdmxdl.ext.Persistence;
import sdmxdl.file.spi.FileCaching;
import sdmxdl.file.spi.Reader;
import sdmxdl.script.spi.ScriptGenerator;
import sdmxdl.web.spi.*;

module sdmxdl.api {
    requires static lombok;
    requires static nbbrd.design;
    requires static nbbrd.service;
    requires static org.jspecify;
    requires java.logging;
    requires java.xml;

    exports sdmxdl;
    exports sdmxdl.ext;
    exports sdmxdl.file;
    exports sdmxdl.file.spi;
    exports sdmxdl.script;
    exports sdmxdl.script.spi;
    exports sdmxdl.web;
    exports sdmxdl.web.spi;

    uses FileCaching;
    uses Reader;
    uses Networking;
    uses Authenticator;
    uses WebCaching;
    uses Driver;
    uses Monitor;
    uses Persistence;
    uses Persistence.Batch;
    uses Registry;
    uses SearchScoringProvider;
    uses ScriptGenerator;
    uses IconProvider;

    provides SearchScoringProvider with
            internal.sdmxdl.web.Bm25ScoringProvider,
            internal.sdmxdl.web.TrigramScoringProvider;
}
