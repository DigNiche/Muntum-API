package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotStore.ReadResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 요청에 쓸 스냅샷을 메모리, Redis, DB 계산 중 어디에서 가져올지 정한다.
 * - 메모리 값은 60초 동안 그대로 쓰고, 다시 읽지 못하면 기한 없이 계속 쓴다
 * - 다시 읽기와 계산은 서버당 한 번에 한 요청(리더)만 한다
 * - Redis에 접근하지 못하면 30초 동안 건너뛴다
 */
@Slf4j
@Component
public class MostSelectedTasteSnapshotProvider {

    private static final Duration MEMORY_FRESH = Duration.ofSeconds(60);
    private static final Duration REDIS_SKIP = Duration.ofSeconds(30);
    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(3);

    private final MostSelectedTasteSnapshotStore store;
    private final MostSelectedTasteReader reader;
    private final Clock clock;
    private final Duration waitTimeout;

    private final AtomicReference<Entry> memory = new AtomicReference<>();
    private final AtomicReference<CompletableFuture<MostSelectedTasteSnapshot>> inFlight = new AtomicReference<>();

    // 아래 네 값은 리더만 읽고 씀
    private volatile Instant redisSkipUntil;
    private volatile boolean redisDegraded;
    private volatile boolean corruptWarned;
    private volatile boolean calculationFailureWarned;

    private record Entry(
        MostSelectedTasteSnapshot snapshot,
        Instant readAt
    ) { }


    /**
     * 리더가 돌려줄 값
     * - toSave가 있으면 대기자를 푼 뒤 Redis에 저장
     */
    private record Outcome(
        MostSelectedTasteSnapshot snapshot,
        MostSelectedTasteSnapshot toSave
    ) {
        static Outcome of(MostSelectedTasteSnapshot snapshot) {
            return new Outcome(snapshot, null);
        }
    }


    /**
     * - 생성자가 2개이기 때문에 필요
     */
    @Autowired // 생성자가 2개라 필요
    public MostSelectedTasteSnapshotProvider(MostSelectedTasteSnapshotStore store, MostSelectedTasteReader reader) {
        this(store, reader, Clock.systemUTC(), WAIT_TIMEOUT);
    }


    /**
     * 테스트용: 가짜 시계와 짧은 대기 상한
     */
    MostSelectedTasteSnapshotProvider(MostSelectedTasteSnapshotStore store, MostSelectedTasteReader reader, Clock clock, Duration waitTimeout) {
        this.store = store;
        this.reader = reader;
        this.clock = clock;
        this.waitTimeout = waitTimeout;
    }


    /**
     * @return 비어 있으면 대기 상한 안에 값이 없었던 것(또는 대기 중 인터럽트)
     * @throws RuntimeException 계산이 실패했고 메모리 값이 없을 때
     */
    public Optional<MostSelectedTasteSnapshot> get() {
        Entry entry = memory.get();
        if (isFresh(entry)) { return Optional.of(entry.snapshot()); }

        CompletableFuture<MostSelectedTasteSnapshot> mine = new CompletableFuture<>();
        CompletableFuture<MostSelectedTasteSnapshot> running = inFlight.compareAndExchange(null, mine);
        if (running != null) { return follow(running); }

        try {
            Outcome outcome = lead();
            mine.complete(outcome.snapshot()); // 저장을 기다리지 않게 대기자를 먼저 푼다
            if (outcome.toSave() != null) {
                saveFromRequest(outcome.toSave());
            }
            return Optional.of(outcome.snapshot());
        } catch (Throwable t) {
            mine.completeExceptionally(t); // 이미 완료된 경우, 아무 일도 없음
            throw t;
        } finally {
            inFlight.compareAndSet(mine, null); // 해제는 항상 마지막
        }
    }


    /**
     * 정기 갱신이 계산한 값으로 바뀜
     */
    public void replaceMemory(MostSelectedTasteSnapshot snapshot) {
        memory.set(new Entry(snapshot, clock.instant()));
    }


    private Optional<MostSelectedTasteSnapshot> follow(CompletableFuture<MostSelectedTasteSnapshot> running) {
        Entry entry = memory.get();
        if (entry != null) {
            return Optional.of(entry.snapshot()); // 옛 값이라도 기다리지 않는다
        }
        try {
            return Optional.of(running.get(waitTimeout.toMillis(), TimeUnit.MILLISECONDS));
        } catch (TimeoutException e) {
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException e) {
            // 리더가 받은 예외를 감싸지 않고 그대로 던진다
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            if (e.getCause() instanceof Error cause) {
                throw cause;
            }
            throw new IllegalStateException(e.getCause());
        }
    }


    private Outcome lead() {
        Entry entry = memory.get(); // 직전 리더, 혹은 정기 갱신이 막 채웠을 수 있음
        if (isFresh(entry)) {
            return Outcome.of(entry.snapshot());
        }
        if (isRedisSkipped()) {
            return previousOrCalculate();
        }

        return switch (store.read()) {
            case ReadResult.Hit hit -> {
                corruptWarned = false;
                redisRecovered();
                yield Outcome.of(remember(hit.snapshot()));
            }
            case ReadResult.Miss miss -> {
                corruptWarned = false;
                yield calculateForSave();
            }
            case ReadResult.Failure failure -> {
                skipRedis(failure.cause());
                yield previousOrCalculate();
            }
            case ReadResult.Corrupt corrupt -> {
                redisRecovered();
                warnCorrupt(corrupt.cause());
                yield Outcome.of(calculateOrPrevious()); // 요청 경로에서는 덮어쓰지 않음
            }
        };
    }


    private Outcome previousOrCalculate() {
        Entry entry = memory.get();
        return Outcome.of(entry != null ? entry.snapshot() : calculateOrPrevious());
    }


    private Outcome calculateForSave() {
        try {
            MostSelectedTasteSnapshot snapshot = calculate();
            return new Outcome(snapshot, snapshot); // 복구 여부는 저장 결과를 보고 정함
        } catch (RuntimeException e) {
            redisRecovered(); // Redis는 응답했음
            return Outcome.of(previousAfterFailure(e));
        }
    }


    private MostSelectedTasteSnapshot calculateOrPrevious() {
        try {
            return calculate();
        } catch (RuntimeException e) {
            return previousAfterFailure(e);
        }
    }


    private MostSelectedTasteSnapshot calculate() {
        MostSelectedTasteSnapshot snapshot = reader.calculateSnapshot();
        calculationFailureWarned = false;
        return remember(snapshot);
    }


    private MostSelectedTasteSnapshot previousAfterFailure(RuntimeException failure) {
        Entry entry = memory.get();
        if (entry == null) {
            throw failure;
        }
        if (!calculationFailureWarned) {
            calculationFailureWarned = true;
            log.warn("taste-cards snapshot calculation failed, serving previous snapshot: {}", failure.toString());
        }
        return entry.snapshot();
    }


    /**
     * - 더 늦게 생성된 스냅샷을 남김
     * - 정기 갱신이 방금 넣은 값을 Redis의 옛 값이 덮지 않도록 함
     */
    private MostSelectedTasteSnapshot remember(MostSelectedTasteSnapshot candidate) {
        Instant now = clock.instant();
        return memory.updateAndGet(current ->
                current != null && current.snapshot().createdAt().isAfter(candidate.createdAt())
                        ? new Entry(current.snapshot(), now)
                        : new Entry(candidate, now)
        ).snapshot();
    }


    private void saveFromRequest(MostSelectedTasteSnapshot snapshot) {
        try {
            store.save(snapshot);
            redisRecovered();
        } catch (RuntimeException e) {
            skipRedis(e);
        }
    }


    private boolean isFresh(Entry entry) {
        return entry != null && clock.instant().isBefore(entry.readAt().plus(MEMORY_FRESH));
    }


    private boolean isRedisSkipped() {
        return redisSkipUntil != null && clock.instant().isBefore(redisSkipUntil);
    }


    private void skipRedis(RuntimeException cause) {
        redisSkipUntil = clock.instant().plus(REDIS_SKIP);
        if (!redisDegraded) {
            redisDegraded = true;
            log.warn("taste-cards redis unavailable, skip 30s: {}", cause.toString());
        }
    }


    private void redisRecovered() {
        if (redisDegraded) {
            redisDegraded = false;
            log.info("taste-cards redis recovered");
        }
    }


    private void warnCorrupt(Exception cause) {
        if (!corruptWarned) {
            corruptWarned = true;
            log.warn("taste-cards snapshot unreadable, recalculating without overwrite: {}", cause.getMessage());
        }
    }
}
