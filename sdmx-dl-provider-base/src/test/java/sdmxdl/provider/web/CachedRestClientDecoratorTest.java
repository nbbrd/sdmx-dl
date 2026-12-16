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

import static _test.sdmxdl.util.CachingAssert.*;
import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.hasItem;
import static sdmxdl.Languages.ANY;
import static sdmxdl.provider.web.CachedRestClientDecorator.getBase;
import static tests.sdmxdl.api.KeyAssert.keys;
import static tests.sdmxdl.api.RepoSamples.*;

import _test.sdmxdl.util.CachingAssert;
import _test.sdmxdl.util.XCountingRestDecorator;
import _test.sdmxdl.util.XRepoRestClient;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import nbbrd.io.function.IOConsumer;
import nbbrd.io.function.IOFunction;
import org.assertj.core.api.HamcrestCondition;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import sdmxdl.*;
import sdmxdl.provider.DataRef;
import sdmxdl.provider.TypedId;
import sdmxdl.provider.caching.DiskCachingSupport;
import sdmxdl.web.WebSource;
import tests.sdmxdl.api.RepoSamples;

/**
 * @author Philippe Charles
 */
public class CachedRestClientDecoratorTest {

    private final URI base = URI.create("cache:rest");
    private final Duration ttl = Duration.ofMillis(100);
    private final Duration dataTtl = Duration.ofMillis(50);

    private final URI languageBase = TypedId.resolveURI(base, ANY.toString());
    private final String flowsId = TypedId.resolveURI(languageBase, "flows").toString();
    private final String flowId =
            TypedId.resolveURI(base, "flow", FLOW_REF.toString()).toString();
    private final String structId =
            TypedId.resolveURI(languageBase, "struct", STRUCT_REF.toString()).toString();
    private final String seriesKeysOnlyId = TypedId.resolveURI(languageBase, "seriesKeysOnly", FLOW_REF.toString())
            .toString();
    private final String noDataId =
            TypedId.resolveURI(languageBase, "noData", FLOW_REF.toString()).toString();

    private CachedRestClientDecorator getClient(CachingAssert.Context ctx) {
        return getClient(ctx, dataTtl);
    }

    private CachedRestClientDecorator getClient(CachingAssert.Context ctx, Duration dataTtl) {
        RestClient original = XRepoRestClient.of(RepoSamples.REPO);
        RestClient counting = XCountingRestDecorator.of(original, ctx.getCount());
        return new CachedRestClientDecorator(counting, ctx.newCache(), base, ttl, dataTtl);
    }

    private String dataId(Query query) {
        return TypedId.resolveURI(
                        languageBase,
                        DiskCachingSupport.DISK_ONLY_KEY_SEGMENT,
                        "data",
                        FLOW_REF.toString(),
                        query.toString())
                .toString();
    }

    @FunctionalInterface
    private interface Method<T> extends IOFunction<CachedRestClientDecorator, T> {}

    @Test
    public void testGetFlows() throws IOException {
        Method<List<Flow>> x = client -> client.getFlows(ANY);

        checkCacheHit(this::getClient, x, new HamcrestCondition<>(hasItem(FLOW)), flowsId, ttl);
    }

    @Test
    public void testGetStructure() throws IOException {
        Method<Structure> x = client -> client.getStructure(STRUCT_REF, ANY);

        checkCacheHit(this::getClient, x, new HamcrestCondition<>(equalTo(STRUCT)), structId, ttl);
    }

    @Test
    public void testGetData() throws IOException {
        for (Key key : keys("all", "M.BE.INDUSTRY", ".BE.INDUSTRY", "A.BE.INDUSTRY")) {
            for (Detail filter : Detail.values()) {
                DataRef ref = DataRef.of(
                        FLOW_REF, Query.builder().key(key).detail(filter).build());

                Method<Collection<Series>> x = client -> {
                    try (Stream<Series> cursor = client.getData(ref, STRUCT, ANY)) {
                        return cursor.collect(toList());
                    }
                };

                HamcrestCondition<Collection<Series>> validator = new HamcrestCondition<>(
                        equalTo(DATA_SET.getDataStream(ref.getQuery()).collect(toList())));

                if (filter.isIgnoreData()) {
                    if (filter.isIgnoreMeta()) {
                        checkCacheHit(this::getClient, x, validator, seriesKeysOnlyId, ttl);
                    } else {
                        checkCacheHit(this::getClient, x, validator, noDataId, ttl);
                    }
                } else {
                    checkCacheHit(this::getClient, x, validator, dataId(ref.getQuery()), dataTtl);
                    checkCacheMiss(ctx -> getClient(ctx, Duration.ZERO), x, validator, dataId(ref.getQuery()), dataTtl);
                    checkCacheMiss(
                            ctx -> getClient(ctx, Duration.ofSeconds(-1)),
                            x,
                            validator,
                            dataId(ref.getQuery()),
                            dataTtl);
                    checkCacheMiss(ctx -> getClient(ctx, Duration.ZERO), x, validator, noDataId, ttl);
                    checkCacheMiss(ctx -> getClient(ctx, Duration.ZERO), x, validator, seriesKeysOnlyId, ttl);
                }
            }
        }
    }

    @Test
    public void testDataCacheIsPerQuery() throws IOException {
        Context ctx = new Context();
        CachedRestClientDecorator client = getClient(ctx);

        IOConsumer<Query> method = query ->
                client.getData(DataRef.of(FLOW_REF, query), STRUCT, ANY).close();

        Query all = Query.builder().key(Key.ALL).build();
        Query recent =
                all.toBuilder().startPeriod(LocalDateTime.of(2010, 1, 1, 0, 0)).build();

        ctx.reset();
        method.acceptWithIO(all);
        method.acceptWithIO(recent);
        method.acceptWithIO(all);
        method.acceptWithIO(recent);
        assertThat(ctx.getCount()).hasValue(2);
        assertThat(ctx.getMap()).containsKeys(dataId(all), dataId(recent));

        ctx.reset();
        method.acceptWithIO(all);
        method.acceptWithIO(all.toBuilder().detail(Detail.DATA_ONLY).build());
        assertThat(ctx.getCount()).hasValue(2);
    }

    @Test
    public void testCacheIsPerLanguage() throws IOException {
        Context ctx = new Context();
        CachedRestClientDecorator client = getClient(ctx);
        Languages french = Languages.parse("fr");
        DataRef ref = DataRef.of(FLOW_REF, Query.ALL);

        for (Languages languages : new Languages[] {ANY, french, ANY, french}) {
            client.getFlows(languages);
            client.getStructure(STRUCT_REF, languages);
            try (Stream<Series> data = client.getData(ref, STRUCT, languages)) {
                assertThat(data.collect(toList())).isNotEmpty();
            }
        }

        assertThat(ctx.getCount()).hasValue(6);
        assertThat(ctx.getMap())
                .containsKeys(
                        TypedId.resolveURI(base, ANY.toString(), "flows").toString(),
                        TypedId.resolveURI(base, french.toString(), "flows").toString(),
                        TypedId.resolveURI(base, ANY.toString(), "struct", STRUCT_REF.toString())
                                .toString(),
                        TypedId.resolveURI(base, french.toString(), "struct", STRUCT_REF.toString())
                                .toString());
    }

    @Test
    public void testDataCacheIsPerLanguageForEveryDetail() throws IOException {
        Languages french = Languages.parse("fr");
        for (Detail detail : Detail.values()) {
            Context ctx = new Context();
            CachedRestClientDecorator client = getClient(ctx, Duration.ofMinutes(1));
            DataRef ref = DataRef.of(FLOW_REF, Query.builder().detail(detail).build());
            for (Languages languages : new Languages[] {ANY, french, ANY, french}) {
                try (Stream<Series> data = client.getData(ref, STRUCT, languages)) {
                    data.count();
                }
            }
            assertThat(ctx.getCount()).as("detail %s", detail).hasValue(2);
        }
    }

    @Test
    public void metadataOnlyDataCacheRespectsNonKeyQueryParameters() throws IOException {
        for (Detail detail : new Detail[] {Detail.NO_DATA, Detail.SERIES_KEYS_ONLY}) {
            Context ctx = new Context();
            RestClient delegate = XCountingRestDecorator.of(XRepoRestClient.of(REPO), ctx.getCount());
            RestClient filteredDelegate = new RestClientDecorator() {
                @Override
                public @NonNull RestClient getDecorated() {
                    return delegate;
                }

                @Override
                public @NonNull Stream<Series> getData(
                        @NonNull DataRef ref, @NonNull Structure structure, @NonNull Languages languages)
                        throws IOException {
                    Stream<Series> data = delegate.getData(ref, structure, languages);
                    return ref.getQuery().getStartPeriod() != null ? data.limit(1) : data;
                }
            };
            CachedRestClientDecorator client =
                    new CachedRestClientDecorator(filteredDelegate, ctx.newCache(), base, ttl, dataTtl);
            Query original = Query.builder().detail(detail).build();
            Query filtered = original.toBuilder()
                    .startPeriod(LocalDateTime.of(2020, 1, 1, 0, 0))
                    .build();
            assertThat(DATA_SET.getData()).hasSizeGreaterThan(1);
            for (Query query : new Query[] {original, filtered, filtered, original}) {
                try (Stream<Series> data = client.getData(DataRef.of(FLOW_REF, query), STRUCT, ANY)) {
                    assertThat(data.collect(toList()))
                            .hasSize(query == filtered ? 1 : DATA_SET.getData().size());
                }
            }
            assertThat(ctx.getCount()).as("detail %s", detail).hasValue(3);
        }
    }

    @Test
    public void failedDataLoadClosesStreamAndIsNotCached() throws IOException {
        Context ctx = new Context();
        AtomicInteger attempts = new AtomicInteger();
        AtomicInteger closed = new AtomicInteger();
        RestClient delegate = XRepoRestClient.of(REPO);
        RestClient failing = new RestClientDecorator() {
            @Override
            public @NonNull RestClient getDecorated() {
                return delegate;
            }

            @Override
            public @NonNull Stream<Series> getData(
                    @NonNull DataRef ref, @NonNull Structure structure, @NonNull Languages languages)
                    throws IOException {
                if (attempts.getAndIncrement() == 0) {
                    return Stream.<Series>generate(() -> {
                                throw new UncheckedIOException(new IOException("read failed"));
                            })
                            .onClose(closed::incrementAndGet);
                }
                return delegate.getData(ref, structure, languages).onClose(closed::incrementAndGet);
            }
        };
        CachedRestClientDecorator client =
                new CachedRestClientDecorator(failing, ctx.newCache(), base, ttl, Duration.ofMinutes(1));
        DataRef ref = DataRef.of(FLOW_REF, Query.ALL);
        assertThatIOException()
                .isThrownBy(() -> client.getData(ref, STRUCT, ANY))
                .withMessage("read failed");
        assertThat(closed).hasValue(1);
        assertThat(ctx.getMap()).isEmpty();
        try (Stream<Series> data = client.getData(ref, STRUCT, ANY)) {
            assertThat(data.collect(toList())).isNotEmpty();
        }
        try (Stream<Series> data = client.getData(ref, STRUCT, ANY)) {
            assertThat(data.collect(toList())).isNotEmpty();
        }
        assertThat(attempts).hasValue(2);
        assertThat(closed).hasValue(2);
    }

    @Test
    public void testNarrowerRequest() throws IOException {
        Context ctx = new Context();
        CachedRestClientDecorator client = getClient(ctx);

        for (Detail filter : new Detail[] {Detail.SERIES_KEYS_ONLY, Detail.NO_DATA}) {
            IOConsumer<Key> method = key -> client.getData(
                            DataRef.of(
                                    FLOW_REF,
                                    Query.builder().key(key).detail(filter).build()),
                            STRUCT,
                            ANY)
                    .close();

            ctx.reset();
            method.acceptWithIO(Key.ALL);
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            assertThat(ctx.getCount()).hasValue(1);

            ctx.reset();
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            method.acceptWithIO(Key.ALL);
            assertThat(ctx.getCount()).hasValue(2);

            ctx.reset();
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            assertThat(ctx.getCount()).hasValue(1);

            ctx.reset();
            method.acceptWithIO(Key.parse("M..INDUSTRY"));
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            assertThat(ctx.getCount()).hasValue(1);

            ctx.reset();
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            method.acceptWithIO(Key.parse("M..INDUSTRY"));
            assertThat(ctx.getCount()).hasValue(2);

            ctx.reset();
            method.acceptWithIO(Key.parse("A.BE.INDUSTRY"));
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            assertThat(ctx.getCount()).hasValue(2);

            ctx.reset();
            method.acceptWithIO(Key.parse("A..INDUSTRY"));
            method.acceptWithIO(Key.parse("M.BE.INDUSTRY"));
            assertThat(ctx.getCount()).hasValue(2);

            ctx.reset();
            method.acceptWithIO(Key.parse("A..INDUSTRY"));
            method.acceptWithIO(Key.parse("M..INDUSTRY"));
            assertThat(ctx.getCount()).hasValue(2);
        }
    }

    @Test
    public void testGetBase() {
        WebSource s1 = WebSource.builder()
                .id("id1")
                .driver("driver1")
                .endpointOf("http://localhost/rest")
                .build();

        assertThat(getBase(s1))
                .hasToString("cache:rest/" + TypedId.getUniqueID(s1))
                .isEqualTo(getBase(s1))
                .isNotEqualTo(getBase(s1.toBuilder().id("id2").build()))
                .isNotEqualTo(getBase(s1.toBuilder().driver("driver2").build()))
                .isNotEqualTo(getBase(
                        s1.toBuilder().endpointOf("http://localhost/stuff").build()))
                .isNotEqualTo(
                        getBase(s1.toBuilder().endpointOf("http://nbb.be/rest").build()))
                .isNotEqualTo(getBase(s1.toBuilder().property("k", "v").build()));
    }
}
