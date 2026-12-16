package sdmxdl.provider.file;

import static _test.sdmxdl.util.CachingAssert.*;
import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static org.hamcrest.CoreMatchers.equalTo;
import static sdmxdl.Languages.ANY;
import static tests.sdmxdl.api.KeyAssert.keys;
import static tests.sdmxdl.api.RepoSamples.*;

import _test.sdmxdl.util.CachingAssert;
import _test.sdmxdl.util.XCountingFileClient;
import _test.sdmxdl.util.XRepoFileClient;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import nbbrd.io.function.IOConsumer;
import nbbrd.io.function.IOFunction;
import org.assertj.core.api.HamcrestCondition;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.Detail;
import sdmxdl.Key;
import sdmxdl.Languages;
import sdmxdl.Query;
import sdmxdl.Series;
import sdmxdl.file.FileSource;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.TypedId;

public class CachedFileClientTest {

    private final URI base = URI.create("cache:file");
    private final Duration ttl = CachedFileClient.DEFAULT_CACHE_TTL;

    private CachedFileClient getClient(CachingAssert.Context ctx) {
        FileClient original = new XRepoFileClient(REPO);
        FileClient counting = new XCountingFileClient(original, ctx.getCount());
        return new CachedFileClient(counting, ctx.newCache(), base);
    }

    @FunctionalInterface
    private interface Method<T> extends IOFunction<CachedFileClient, T> {}

    @Test
    public void testDecode() throws IOException {
        String decodeKey = TypedId.resolveURI(base, ANY.toString(), "decode").toString();
        Method<FileInfo> x = client -> client.decode(ANY);

        checkCacheHit(
                this::getClient, x, new HamcrestCondition<>(equalTo(XRepoFileClient.infoOf(REPO))), decodeKey, ttl);
    }

    @Test
    public void cacheHitsDoNotInitializeLazyClient() throws IOException {
        Context ctx = new Context();
        FileClient original = new XRepoFileClient(REPO);
        FileClient warm = new CachedFileClient(original, ctx.newCache(), base);
        FileInfo info = warm.decode(ANY);
        DataRef ref =
                DataRef.of(FLOW_REF, Query.builder().detail(Detail.NO_DATA).build());
        try (Stream<Series> data = warm.loadData(info, ref, ANY)) {
            assertThat(data.collect(toList())).isNotEmpty();
        }

        AtomicInteger initializations = new AtomicInteger();
        FileClient client = new CachedFileClient(
                new LazyFileClient(() -> {
                    initializations.incrementAndGet();
                    return original;
                }),
                ctx.newCache(),
                base);
        assertThat(client.decode(ANY)).isEqualTo(info);
        try (Stream<Series> data = client.loadData(info, ref, ANY)) {
            assertThat(data.collect(toList())).isNotEmpty();
        }
        assertThat(initializations).hasValue(0);

        assertThat(client.decode(Languages.parse("fr"))).isEqualTo(info);
        assertThat(client.testClient(ANY)).isEmpty();
        assertThat(client.getMarker()).isEqualTo(original.getMarker());
        assertThat(initializations).hasValue(1);
    }

    @Test
    public void testLoadData() throws IOException {
        String loadDataKey =
                TypedId.resolveURI(base, ANY.toString(), "loadData").toString();

        for (Key key : keys("all", "M.BE.INDUSTRY", ".BE.INDUSTRY", "A.BE.INDUSTRY")) {
            for (Detail detail : Detail.values()) {
                DataRef ref = DataRef.of(
                        FLOW_REF, Query.builder().key(key).detail(detail).build());

                Method<Collection<Series>> x = client -> {
                    try (Stream<Series> stream = client.loadData(client.decode(ANY), ref, ANY)) {
                        return stream.collect(toList());
                    }
                };

                HamcrestCondition<Collection<Series>> validator = new HamcrestCondition<>(
                        equalTo(DATA_SET.getDataStream(ref.getQuery()).collect(toList())));

                if (detail.isIgnoreData()) {
                    checkCacheHit(this::getClient, x, validator, loadDataKey, ttl);
                } else {
                    checkCacheMiss(this::getClient, x, validator, loadDataKey, ttl);
                }
            }
        }
    }

    @Test
    public void testCopyAllNoData() throws IOException {
        Context ctx = new Context();
        CachedFileClient client = getClient(ctx);

        FileInfo info = client.decode(ANY);
        IOConsumer<Key> x = key -> client.loadData(
                        info,
                        DataRef.of(
                                FLOW_REF,
                                Query.builder()
                                        .key(key)
                                        .detail(Detail.SERIES_KEYS_ONLY)
                                        .build()),
                        ANY)
                .close();

        ctx.reset();
        x.acceptWithIO(Key.ALL);
        x.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
        assertThat(ctx.getCount()).hasValue(1);

        ctx.reset();
        x.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
        x.acceptWithIO(Key.ALL);
        assertThat(ctx.getCount()).hasValue(1);
    }

    @Test
    public void cacheSeparatesSourcePathsAndLanguages() throws IOException {
        Context ctx = new Context();
        FileClient delegate = new XCountingFileClient(new XRepoFileClient(REPO), ctx.getCount());
        FileSource source = FileSource.builder()
                .data(Paths.get("a").toFile())
                .structure(Paths.get("bc").toFile())
                .build();
        FileSource colliding = FileSource.builder()
                .data(Paths.get("ab").toFile())
                .structure(Paths.get("c").toFile())
                .build();
        FileSource noStructure =
                FileSource.builder().data(Paths.get("a").toFile()).build();
        FileSource namedNull = FileSource.builder()
                .data(Paths.get("a").toFile())
                .structure(Paths.get("null").toFile())
                .build();
        FileClient[] clients = {
            CachedFileClient.of(delegate, ctx.newCache(), source),
            CachedFileClient.of(delegate, ctx.newCache(), source),
            CachedFileClient.of(delegate, ctx.newCache(), colliding),
            CachedFileClient.of(delegate, ctx.newCache(), noStructure),
            CachedFileClient.of(delegate, ctx.newCache(), namedNull)
        };
        Languages[] languages = {ANY, Languages.parse("fr"), ANY, ANY, ANY};
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < clients.length; i++) {
                assertThat(clients[i].decode(languages[i])).isEqualTo(XRepoFileClient.infoOf(REPO));
            }
        }
        assertThat(ctx.getCount()).hasValue(clients.length);
        assertThat(ctx.getMap()).hasSize(clients.length);
    }

    @Test
    public void cachedDataIsIsolatedByLanguageOnOneClient() throws IOException {
        Context ctx = new Context();
        FileClient delegate = new XCountingFileClient(new XRepoFileClient(REPO), ctx.getCount());
        FileSource source =
                FileSource.builder().data(Paths.get("data.xml").toFile()).build();
        FileClient client = CachedFileClient.of(delegate, ctx.newCache(), source);
        Languages english = Languages.parse("en");
        Languages french = Languages.parse("fr");
        FileInfo info = XRepoFileClient.infoOf(REPO);
        DataRef ref =
                DataRef.of(FLOW_REF, Query.builder().detail(Detail.NO_DATA).build());

        for (Languages languages : new Languages[] {english, french, english, french}) {
            try (Stream<Series> data = client.loadData(info, ref, languages)) {
                assertThat(data.collect(toList())).hasSameSizeAs(DATA_SET.getData());
            }
        }
        assertThat(ctx.getCount()).hasValue(2);
        assertThat(ctx.getMap()).hasSize(2);
    }

    @Test
    public void forwardsAndCachesEachRequestLanguage() throws IOException {
        Context ctx = new Context();
        FileClient original = new XRepoFileClient(REPO);
        FileClient delegate = new FileClient() {
            @Override
            public sdmxdl.provider.Marker getMarker() {
                return original.getMarker();
            }

            @Override
            public java.util.@NonNull Optional<URI> testClient(@NonNull Languages languages) {
                assertThat(languages).isEqualTo(Languages.parse("fr"));
                return java.util.Optional.empty();
            }

            @Override
            public @NonNull FileInfo decode(@NonNull Languages languages) throws IOException {
                ctx.getCount().incrementAndGet();
                FileInfo info = original.decode(languages);
                return FileInfo.of(
                        info.getDataType(),
                        info.getStructure().toBuilder()
                                .name(languages.toString())
                                .build());
            }

            @Override
            public @NonNull Stream<Series> loadData(
                    @NonNull FileInfo info, @NonNull DataRef ref, @NonNull Languages languages) throws IOException {
                ctx.getCount().incrementAndGet();
                return original.loadData(info, ref, languages)
                        .map(series -> series.toBuilder()
                                .meta("language", languages.toString())
                                .build());
            }
        };
        FileSource source =
                FileSource.builder().data(Paths.get("data.xml").toFile()).build();
        FileClient client = CachedFileClient.of(delegate, ctx.newCache(), source);
        Languages en = Languages.parse("en");
        Languages fr = Languages.parse("fr");
        DataRef ref =
                DataRef.of(FLOW_REF, Query.builder().detail(Detail.NO_DATA).build());
        assertThat(client.testClient(fr)).isEmpty();
        for (Languages languages : new Languages[] {en, fr, en, fr}) {
            FileInfo info = client.decode(languages);
            assertThat(info.getStructure().getName()).isEqualTo(languages.toString());
            try (Stream<Series> data = client.loadData(info, ref, languages)) {
                assertThat(data.collect(toList()))
                        .isNotEmpty()
                        .allSatisfy(
                                series -> assertThat(series.getMeta()).containsEntry("language", languages.toString()));
            }
        }
        assertThat(ctx.getCount()).hasValue(4);
        URI oldBase =
                TypedId.resolveURI(URI.create("cache:file"), source.getData().toString(), "none", fr.toString());
        assertThat(ctx.getMap())
                .containsKeys(
                        TypedId.resolveURI(oldBase, "decode").toString(),
                        TypedId.resolveURI(oldBase, "loadData").toString());
        try (Stream<Series> data = client.loadData(XRepoFileClient.infoOf(REPO), DataRef.of(FLOW_REF, Query.ALL), fr)) {
            assertThat(data.collect(toList()))
                    .isNotEmpty()
                    .allSatisfy(series -> assertThat(series.getMeta()).containsEntry("language", fr.toString()));
        }
        assertThat(ctx.getCount()).hasValue(5);
    }

    @Test
    public void failedDecodeIsNotCached() throws IOException {
        Context ctx = new Context();
        FileClient delegate = new XRepoFileClient(REPO);
        FileClient failing = new FileClient() {
            private int attempts;

            @Override
            public sdmxdl.provider.Marker getMarker() {
                return delegate.getMarker();
            }

            @Override
            public java.util.@NonNull Optional<URI> testClient(@NonNull Languages languages) throws IOException {
                return delegate.testClient(languages);
            }

            @Override
            public @NonNull FileInfo decode(@NonNull Languages languages) throws IOException {
                if (attempts++ == 0) {
                    throw new IOException("decode failed");
                }
                return delegate.decode(languages);
            }

            @Override
            public @NonNull Stream<Series> loadData(
                    @NonNull FileInfo info, @NonNull DataRef ref, @NonNull Languages languages) throws IOException {
                return delegate.loadData(info, ref, languages);
            }
        };
        CachedFileClient client = new CachedFileClient(failing, ctx.newCache(), base);
        assertThatIOException().isThrownBy(() -> client.decode(ANY)).withMessage("decode failed");
        assertThat(ctx.getMap()).isEmpty();
        assertThat(client.decode(ANY)).isEqualTo(XRepoFileClient.infoOf(REPO));
        assertThat(ctx.getMap()).hasSize(1);
    }

    @Test
    public void failedDataLoadClosesStreamAndIsNotCached() throws IOException {
        Context ctx = new Context();
        FileClient delegate = new XRepoFileClient(REPO);
        AtomicInteger attempts = new AtomicInteger();
        AtomicInteger closed = new AtomicInteger();
        FileClient failing = new FileClient() {
            @Override
            public sdmxdl.provider.Marker getMarker() {
                return delegate.getMarker();
            }

            @Override
            public java.util.@NonNull Optional<URI> testClient(@NonNull Languages languages) throws IOException {
                return delegate.testClient(languages);
            }

            @Override
            public @NonNull FileInfo decode(@NonNull Languages languages) throws IOException {
                return delegate.decode(languages);
            }

            @Override
            public @NonNull Stream<Series> loadData(
                    @NonNull FileInfo info, @NonNull DataRef ref, @NonNull Languages languages) throws IOException {
                assertThat(ref.getQuery().getKey()).isEqualTo(Key.ALL);
                assertThat(ref.getQuery().getDetail()).isEqualTo(Detail.NO_DATA);
                if (attempts.getAndIncrement() == 0) {
                    return Stream.<Series>generate(() -> {
                                throw new UncheckedIOException(new IOException("read failed"));
                            })
                            .onClose(closed::incrementAndGet);
                }
                return delegate.loadData(info, ref, languages).onClose(closed::incrementAndGet);
            }
        };
        CachedFileClient client = new CachedFileClient(failing, ctx.newCache(), base);
        FileInfo info = delegate.decode(ANY);
        DataRef ref =
                DataRef.of(FLOW_REF, Query.builder().detail(Detail.NO_DATA).build());
        assertThatExceptionOfType(UncheckedIOException.class)
                .isThrownBy(() -> client.loadData(info, ref, ANY))
                .withCauseInstanceOf(IOException.class);
        assertThat(closed).hasValue(1);
        assertThat(ctx.getMap()).isEmpty();
        try (Stream<Series> stream = client.loadData(info, ref, ANY)) {
            assertThat(stream.collect(toList())).isNotEmpty();
        }
        try (Stream<Series> stream = client.loadData(info, ref, ANY)) {
            assertThat(stream.collect(toList())).isNotEmpty();
        }
        assertThat(attempts).hasValue(2);
        assertThat(closed).hasValue(2);
    }
}
