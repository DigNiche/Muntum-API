package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.program.repository.ProgramScrapCount;
import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ScrapStatsSnapshotHolderTest {

    /** 시간을 직접 움직이는 가짜 시계 */
    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-07T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final UUID x = UUID.randomUUID();
    private final UUID y = UUID.randomUUID();

    private VibeMateQueryRepository repository;
    private MutableClock clock;
    private ScrapStatsSnapshotHolder holder;

    @BeforeEach
    void setUp() {
        repository = mock(VibeMateQueryRepository.class);
        clock = new MutableClock();
        holder = new ScrapStatsSnapshotHolder(repository, clock);
        when(repository.countAllEligibleScrappers(COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS)).thenReturn(7L);
        when(repository.countAllEligibleScrapsByProgram(COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS))
                .thenReturn(List.of(new ProgramScrapCount(x, 5L), new ProgramScrapCount(y, 2L)));
    }

    @Test
    @DisplayName("H-1 갱신 전에는 비어 있고 저장소를 부르지 않는다")
    void h1() {
        assertThat(holder.current()).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("H-2 refresh는 O_all, o_p_all, 시각을 담아 보관한다")
    void h2() {
        ScrapStatsSnapshot refreshed = holder.refresh();

        assertThat(refreshed.eligibleScrappers()).isEqualTo(7);
        assertThat(refreshed.scrapsByProgram()).isEqualTo(Map.of(x, 5L, y, 2L));
        assertThat(refreshed.computedAt()).isEqualTo(clock.instant());
        assertThat(holder.current()).containsSame(refreshed);
    }

    @Test
    @DisplayName("H-3 15분까지는 쓰고 15분 1초부터는 쓰지 않는다")
    void h3() {
        holder.refresh();

        clock.advance(SNAPSHOT_MAX_AGE);
        assertThat(holder.current()).isPresent();

        clock.advance(Duration.ofSeconds(1));
        assertThat(holder.current()).isEmpty();
    }

    @Test
    @DisplayName("H-4 갱신이 실패하면 예외를 던지고 이전 스냅샷을 그대로 둔다")
    void h4() {
        ScrapStatsSnapshot first = holder.refresh();
        when(repository.countAllEligibleScrappers(COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS))
                .thenThrow(new IllegalStateException("db down"));
        clock.advance(Duration.ofMinutes(5));

        assertThatThrownBy(() -> holder.refresh()).isInstanceOf(IllegalStateException.class);
        Optional<ScrapStatsSnapshot> current = holder.current();
        assertThat(current).containsSame(first);
    }
}
