package sdmxdl.provider.caching;

import static org.assertj.core.api.Assertions.assertThat;
import static tests.sdmxdl.ext.CacheAssert.assertRepositoryCompliance;

import java.time.Clock;
import java.time.Duration;
import org.assertj.core.api.Condition;
import org.junit.jupiter.api.Test;
import sdmxdl.DataRepository;
import sdmxdl.web.Credentials;
import tests.sdmxdl.ext.FakeClock;

class DualCacheTest {

    @Test
    void testCompliance() {
        Clock clock = Clock.systemDefaultZone();
        assertRepositoryCompliance(DualCache.<DataRepository>builder()
                .first(MemCache.<DataRepository>builder().clock(clock).build())
                .second(MemCache.<DataRepository>builder().clock(clock).build())
                .clock(clock)
                .build());
    }

    @Test
    void testNullObject() {
        FakeClock clock = new FakeClock();
        Duration ttl = Duration.ofMinutes(5);

        MemCache<Credentials> first =
                MemCache.<Credentials>builder().clock(clock).build();
        MemCache<Credentials> second =
                MemCache.<Credentials>builder().clock(clock).build();

        DualCache<Credentials> x = DualCache.<Credentials>builder()
                .first(first)
                .second(second)
                .clock(clock)
                .nullObjectPredicate(Credentials::isEmpty)
                .nullObjectSupplier(() -> Credentials.empty(clock.instant().plus(ttl)))
                .build();

        clock.set(1000);
        assertThat(x.get("KEY1")).isNull();

        assertThat(first.get("KEY1"))
                .isNotNull()
                .is(new Condition<>(
                        credentials -> credentials != null && credentials.isEmpty(),
                        "Null object should be stored in first cache"));

        assertThat(second.get("KEY1")).isNull();

        clock.plus(ttl.toMillis() + 1);
        assertThat(first.get("KEY1")).isNull();
    }

    @Test
    void testFirstKeyPredicate() {
        Clock clock = Clock.systemDefaultZone();
        MemCache<DataRepository> first =
                MemCache.<DataRepository>builder().clock(clock).build();
        MemCache<DataRepository> second =
                MemCache.<DataRepository>builder().clock(clock).build();

        DualCache<DataRepository> x = DualCache.<DataRepository>builder()
                .first(first)
                .second(second)
                .clock(clock)
                .firstKeyPredicate(key -> !key.startsWith("skip"))
                .build();

        DataRepository value = DataRepository.builder()
                .ttl(clock.instant(), Duration.ofMinutes(5))
                .build();

        x.put("skip1", value);
        assertThat(first.get("skip1")).isNull();
        assertThat(second.get("skip1")).isEqualTo(value);
        assertThat(x.get("skip1")).isEqualTo(value);
        assertThat(first.get("skip1")).isNull();

        x.put("keep1", value);
        assertThat(first.get("keep1")).isEqualTo(value);
        assertThat(second.get("keep1")).isEqualTo(value);
    }
}
