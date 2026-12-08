package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SnapshotScrapStatsProviderTest {

    private final UUID me = UUID.randomUUID();
    private final UUID x = UUID.randomUUID();
    private final UUID z = UUID.randomUUID();

    private ScrapStatsSnapshotHolder holder;
    private LiveScrapStatsProvider live;
    private VibeMateQueryRepository repository;
    private SnapshotScrapStatsProvider provider;

    @BeforeEach
    void setUp() {
        holder = mock(ScrapStatsSnapshotHolder.class);
        live = mock(LiveScrapStatsProvider.class);
        repository = mock(VibeMateQueryRepository.class);
        provider = new SnapshotScrapStatsProvider(holder, live, repository);
    }

    private void snapshot(long eligibleScrappers, Map<UUID, Long> byProgram) {
        when(holder.current()).thenReturn(Optional.of(new ScrapStatsSnapshot(eligibleScrappers, byProgram, Instant.EPOCH)));
    }

    private void myScraps(long count) {
        when(repository.countMyEligibleScraps(me, COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS)).thenReturn(count);
    }

    @Test
    @DisplayName("P-1 스냅샷이 없으면 라이브로 센다")
    void p1() {
        when(holder.current()).thenReturn(Optional.empty());
        when(live.everyoneWithScrap(me)).thenReturn(6L);
        when(live.everyoneScrapCounts(me, List.of(x))).thenReturn(Map.of(x, 2L));

        assertThat(provider.everyoneWithScrap(me)).isEqualTo(6);
        assertThat(provider.everyoneScrapCounts(me, List.of(x))).isEqualTo(Map.of(x, 2L));
        verify(repository, never()).countMyEligibleScraps(any(), any(), any(), any());
    }

    @Test
    @DisplayName("P-2 O = O_all - 내가 집계 대상이면 1")
    void p2() {
        snapshot(7, Map.of());
        myScraps(2);
        assertThat(provider.everyoneWithScrap(me)).isEqualTo(6);
    }

    @Test
    @DisplayName("P-3 내 스크랩이 없으면 빼지 않고, 0보다 작아지지 않는다")
    void p3() {
        snapshot(7, Map.of());
        myScraps(0);
        assertThat(provider.everyoneWithScrap(me)).isEqualTo(7);

        snapshot(0, Map.of());
        myScraps(1);
        assertThat(provider.everyoneWithScrap(me)).isEqualTo(0);
        verify(live, never()).everyoneWithScrap(any());
    }

    @Test
    @DisplayName("P-4 스냅샷에 없는 후보만 라이브로 센다")
    void p4() {
        snapshot(7, Map.of(x, 5L));
        when(live.everyoneScrapCounts(me, List.of(z))).thenReturn(Map.of(z, 1L));

        assertThat(provider.everyoneScrapCounts(me, List.of(x, z))).isEqualTo(Map.of(x, 5L, z, 1L));
        verify(live).everyoneScrapCounts(me, List.of(z));
    }

    @Test
    @DisplayName("P-5 스냅샷에 다 있으면 라이브를 부르지 않는다")
    void p5() {
        snapshot(7, Map.of(x, 5L, z, 1L));
        assertThat(provider.everyoneScrapCounts(me, List.of(x, z))).isEqualTo(Map.of(x, 5L, z, 1L));
        verifyNoInteractions(live);
    }
}
