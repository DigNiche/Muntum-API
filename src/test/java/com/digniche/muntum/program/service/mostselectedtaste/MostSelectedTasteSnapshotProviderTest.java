package com.digniche.muntum.program.service.mostselectedtaste;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotStore.ReadResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@Timeout(10)
class MostSelectedTasteSnapshotProviderTest {

    private static final Instant START = Instant.parse("2026-12-01T00:00:00Z");

    @Mock private MostSelectedTasteSnapshotStore store;
    @Mock private MostSelectedTasteReader reader;

    private final MutableClock clock = new MutableClock(START);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(MostSelectedTasteSnapshotProvider.class);

    // createdAt이 뒤로 갈수록 새 값이다
    private final MostSelectedTasteSnapshot v1 = snapshot(1);
    private final MostSelectedTasteSnapshot v2 = snapshot(2);
    private final MostSelectedTasteSnapshot v3 = snapshot(3);

    private MostSelectedTasteSnapshotProvider provider;

    @BeforeEach
    void setUp() {
        provider = provider(Duration.ofSeconds(5));
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    @Test
    void T01_신선한_메모리면_Redis와_DB를_보지_않는다() {
        provider.replaceMemory(v1);
        clock.advance(Duration.ofSeconds(59));

        assertThat(provider.get()).containsSame(v1);
        verifyNoInteractions(store, reader);
    }

    @Test
    void T02_60초가_지나면_다시_읽고_메모리를_바꾼다() {
        provider.replaceMemory(v1);
        clock.advance(Duration.ofSeconds(60));
        when(store.read()).thenReturn(new ReadResult.Hit(v2));

        assertThat(provider.get()).containsSame(v2);
        assertThat(provider.get()).containsSame(v2);
        verify(store, times(1)).read();
        verifyNoInteractions(reader);
    }

    @Test
    void T03_키가_없으면_계산해_저장하고_메모리에_둔다() {
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot()).thenReturn(v1);

        assertThat(provider.get()).containsSame(v1);
        assertThat(provider.get()).containsSame(v1);
        verify(reader, times(1)).calculateSnapshot();
        verify(store, times(1)).save(v1);
    }

    @Test
    void T04_Redis_오류면_옛_값을_쓰고_30초_동안_다시_읽지_않는다() {
        provider.replaceMemory(v1);
        clock.advance(Duration.ofSeconds(60));
        when(store.read()).thenReturn(failure());

        assertThat(provider.get()).containsSame(v1);
        clock.advance(Duration.ofSeconds(29));
        assertThat(provider.get()).containsSame(v1);

        verify(store, times(1)).read();
        verify(store, never()).save(any());
        verifyNoInteractions(reader);
        assertThat(messages(Level.WARN)).singleElement().asString()
                .startsWith("taste-cards redis unavailable").contains("down");
    }

    @Test
    void T05_장애가_이어져도_WARN은_한_번이고_성공하면_복구를_남긴다() {
        provider.replaceMemory(v1);
        clock.advance(Duration.ofSeconds(60));
        when(store.read()).thenReturn(failure(), failure(), new ReadResult.Hit(v2));

        provider.get();
        clock.advance(Duration.ofSeconds(30));
        provider.get();
        clock.advance(Duration.ofSeconds(30));
        assertThat(provider.get()).containsSame(v2);

        verify(store, times(3)).read();
        assertThat(messages(Level.WARN)).hasSize(1);
        assertThat(messages(Level.INFO)).containsExactly("taste-cards redis recovered");
    }

    @Test
    void T06_Redis_오류이고_옛_값이_없으면_계산만_하고_저장하지_않는다() {
        when(store.read()).thenReturn(failure());
        when(reader.calculateSnapshot()).thenReturn(v1);

        assertThat(provider.get()).containsSame(v1);
        verify(store, never()).save(any());

        clock.advance(Duration.ofSeconds(29));
        assertThat(provider.get()).containsSame(v1);
        verify(store, times(1)).read();
    }

    @Test
    void T07_건너뛰는_중이고_옛_값이_없으면_Redis를_보지_않고_계산한다() {
        when(store.read()).thenReturn(failure());
        when(reader.calculateSnapshot()).thenThrow(new IllegalStateException("db")).thenReturn(v1);
        assertThatThrownBy(provider::get).hasMessage("db");

        assertThat(provider.get()).containsSame(v1);
        verify(store, times(1)).read();
        verify(store, never()).save(any());
    }

    @Test
    void T08_깨진_값이면_계산하되_덮어쓰지_않고_건너뛰지도_않는다() {
        when(store.read()).thenReturn(corrupt(), new ReadResult.Hit(v2));
        when(reader.calculateSnapshot()).thenReturn(v1);

        assertThat(provider.get()).containsSame(v1);
        verify(store, never()).save(any());

        clock.advance(Duration.ofSeconds(60));
        assertThat(provider.get()).containsSame(v2);
        verify(store, times(2)).read();
    }

    @Test
    void T09_깨진_값_WARN은_연속_첫_번째만이고_정상_응답_뒤에는_다시_남긴다() {
        when(store.read()).thenReturn(corrupt(), corrupt(), new ReadResult.Miss(), corrupt());
        when(reader.calculateSnapshot()).thenReturn(v1, v2, v3, v3);

        provider.get();
        clock.advance(Duration.ofSeconds(60));
        provider.get();
        assertThat(messages(Level.WARN)).hasSize(1);

        clock.advance(Duration.ofSeconds(60));
        provider.get();
        clock.advance(Duration.ofSeconds(60));
        provider.get();
        assertThat(messages(Level.WARN)).hasSize(2)
                .allMatch(message -> message.startsWith("taste-cards snapshot unreadable"));
    }

    @Test
    void T10_저장에_실패해도_계산한_값을_주고_30초_건너뛴다() {
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot()).thenReturn(v1);
        doThrow(new RedisConnectionFailureException("save-down")).when(store).save(v1);

        assertThat(provider.get()).containsSame(v1);

        clock.advance(Duration.ofSeconds(29));
        assertThat(provider.get()).containsSame(v1);
        clock.advance(Duration.ofSeconds(31));
        // 구간 밖이지만 메모리가 옛 값이라 다시 읽는다
        assertThat(provider.get()).containsSame(v1);
        verify(store, times(2)).read();
        assertThat(messages(Level.WARN)).singleElement().asString().contains("save-down");
        assertThat(messages(Level.INFO)).isEmpty();
    }

    @Test
    void T11_동시에_요청해도_계산은_한_번이다() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch calculating = new CountDownLatch(1);
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot()).thenAnswer(invocation -> {
            calculating.countDown();
            release.await(5, TimeUnit.SECONDS);
            return v1;
        });

        List<Call> calls = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            calls.add(Call.start(provider));
        }
        assertThat(calculating.await(2, TimeUnit.SECONDS)).isTrue();
        release.countDown();

        for (Call call : calls) {
            assertThat(call.result()).containsSame(v1);
        }
        verify(reader, times(1)).calculateSnapshot();
    }

    @Test
    void T12_옛_값이_있으면_계산을_기다리지_않는다() throws Exception {
        provider.replaceMemory(v1);
        clock.advance(Duration.ofSeconds(60));
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch calculating = new CountDownLatch(1);
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot()).thenAnswer(invocation -> {
            calculating.countDown();
            release.await(5, TimeUnit.SECONDS);
            return v2;
        });
        Call leader = Call.start(provider);
        assertThat(calculating.await(2, TimeUnit.SECONDS)).isTrue();

        assertThat(provider.get()).containsSame(v1);

        release.countDown();
        assertThat(leader.result()).containsSame(v2);
    }

    @Test
    void T13_옛_값이_없고_대기_상한을_넘기면_빈_결과다() throws Exception {
        provider = provider(Duration.ofMillis(200));
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch calculating = new CountDownLatch(1);
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot()).thenAnswer(invocation -> {
            calculating.countDown();
            release.await(5, TimeUnit.SECONDS);
            return v1;
        });
        Call leader = Call.start(provider);
        assertThat(calculating.await(2, TimeUnit.SECONDS)).isTrue();

        assertThat(provider.get()).isEmpty();

        release.countDown();
        assertThat(leader.result()).containsSame(v1);
        assertThat(provider.get()).containsSame(v1);
    }

    @Test
    void T14_계산이_실패하면_대기자도_같은_예외를_받고_다음_요청이_다시_계산한다() throws Exception {
        IllegalStateException failure = new IllegalStateException("db");

        assertLeaderAndWaiterReceive(failure);

        assertThat(provider.get()).containsSame(v1);
        verify(reader, times(2)).calculateSnapshot();
    }

    @Test
    void T15_Error로_끝나도_대기자를_풀어_준다() throws Exception {
        AssertionError failure = new AssertionError("boom");

        assertLeaderAndWaiterReceive(failure);

        assertThat(provider.get()).containsSame(v1);
    }

    @Test
    void T16_읽는_사이_정기_갱신이_넣은_새_값을_옛_값이_덮지_않는다() {
        when(store.read()).thenAnswer(invocation -> {
            provider.replaceMemory(v2);
            clock.advance(Duration.ofSeconds(60));
            return new ReadResult.Hit(v1);
        });
        clock.advance(Duration.ofSeconds(1));
        provider.replaceMemory(v1);
        clock.advance(Duration.ofSeconds(60));

        assertThat(provider.get()).containsSame(v2);
        assertThat(provider.get()).containsSame(v2);
        verify(store, times(1)).read();
    }

    @Test
    void T17_계산이_실패하면_그_시점의_메모리_값을_주고_WARN은_연속_첫_번째만이다() {
        provider.replaceMemory(v1);
        clock.advance(Duration.ofSeconds(60));
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot())
                .thenAnswer(invocation -> {
                    provider.replaceMemory(v2); // 계산 중 정기 갱신이 끼어듦
                    throw new IllegalStateException("db");
                })
                .thenThrow(new IllegalStateException("db"))
                .thenReturn(v3)
                .thenThrow(new IllegalStateException("db"));

        assertThat(provider.get()).containsSame(v2);
        clock.advance(Duration.ofSeconds(60));
        assertThat(provider.get()).containsSame(v2);
        assertThat(messages(Level.WARN)).hasSize(1);
        verify(store, never()).save(any());

        assertThat(provider.get()).containsSame(v3); // 계산 성공
        clock.advance(Duration.ofSeconds(60));
        assertThat(provider.get()).containsSame(v3);
        assertThat(messages(Level.WARN)).hasSize(2)
                .allMatch(message -> message.startsWith("taste-cards snapshot calculation failed"));
    }

    @Test
    void T18_대기_중_인터럽트되면_빈_결과를_주고_플래그를_되살린다() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch calculating = new CountDownLatch(1);
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot()).thenAnswer(invocation -> {
            calculating.countDown();
            release.await(5, TimeUnit.SECONDS);
            return v1;
        });
        Call leader = Call.start(provider);
        assertThat(calculating.await(2, TimeUnit.SECONDS)).isTrue();
        Call waiter = Call.start(provider);
        waiter.awaitWaiting();

        waiter.thread.interrupt();

        assertThat(waiter.result()).isEmpty();
        assertThat(waiter.interrupted).isTrue();
        release.countDown();
        assertThat(leader.result()).containsSame(v1);
    }

    @Test
    void 빈_스냅샷도_메모리에_보관한다() {
        MostSelectedTasteSnapshot empty = new MostSelectedTasteSnapshot(START, List.of());
        when(store.read()).thenReturn(new ReadResult.Hit(empty));

        assertThat(provider.get()).containsSame(empty);
        assertThat(provider.get()).containsSame(empty);
        verify(store, times(1)).read();
    }

    /** 리더의 계산이 failure로 끝나게 하고, 리더와 대기자가 같은 객체를 받는지 확인한다. 이후 계산은 v1 */
    private void assertLeaderAndWaiterReceive(Throwable failure) throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch calculating = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        when(store.read()).thenReturn(new ReadResult.Miss());
        when(reader.calculateSnapshot()).thenAnswer(invocation -> {
            if (!first.getAndSet(false)) {
                return v1;
            }
            calculating.countDown();
            release.await(5, TimeUnit.SECONDS);
            throw failure;
        });
        Call leader = Call.start(provider);
        assertThat(calculating.await(2, TimeUnit.SECONDS)).isTrue();
        Call waiter = Call.start(provider);
        waiter.awaitWaiting();

        release.countDown();

        assertThat(leader.failure()).isSameAs(failure);
        assertThat(waiter.failure()).isSameAs(failure);
    }

    private MostSelectedTasteSnapshotProvider provider(Duration waitTimeout) {
        return new MostSelectedTasteSnapshotProvider(store, reader, clock, waitTimeout);
    }

    private List<String> messages(Level level) {
        return logs.list.stream()
                .filter(event -> event.getLevel() == level)
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }

    private static MostSelectedTasteSnapshot snapshot(int order) {
        return new MostSelectedTasteSnapshot(START.plusSeconds(order),
                List.of(new RankedKeyword(UUID.randomUUID(), "키워드" + order, order, List.of(UUID.randomUUID()))));
    }

    private static ReadResult failure() {
        return new ReadResult.Failure(new RedisConnectionFailureException("down"));
    }

    private static ReadResult corrupt() {
        return new ReadResult.Corrupt(new IllegalStateException("broken"));
    }

    /** 별도 스레드에서 get()을 한 번 호출한다 */
    private static final class Call {
        private final AtomicReference<Optional<MostSelectedTasteSnapshot>> result = new AtomicReference<>();
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private volatile boolean interrupted;
        private Thread thread;

        static Call start(MostSelectedTasteSnapshotProvider provider) {
            Call call = new Call();
            call.thread = new Thread(() -> {
                try {
                    call.result.set(provider.get());
                } catch (Throwable t) {
                    call.failure.set(t);
                }
                call.interrupted = Thread.currentThread().isInterrupted();
            });
            call.thread.start();
            return call;
        }

        /** 대기 상한이 있는 future 대기에 들어갈 때까지 기다린다 */
        void awaitWaiting() {
            await().atMost(Duration.ofSeconds(2)).until(() -> thread.getState() == Thread.State.TIMED_WAITING);
        }

        Optional<MostSelectedTasteSnapshot> result() throws InterruptedException {
            join();
            assertThat(failure.get()).isNull();
            return result.get();
        }

        Throwable failure() throws InterruptedException {
            join();
            return failure.get();
        }

        private void join() throws InterruptedException {
            thread.join(5_000);
            assertThat(thread.isAlive()).isFalse();
        }
    }

    private static final class MutableClock extends Clock {
        private volatile Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
