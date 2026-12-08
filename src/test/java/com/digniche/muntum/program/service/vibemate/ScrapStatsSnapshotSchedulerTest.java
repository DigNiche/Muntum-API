package com.digniche.muntum.program.service.vibemate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ScrapStatsSnapshotSchedulerTest {

    private ScrapStatsSnapshotHolder holder;
    private ScrapStatsSnapshotScheduler scheduler;

    @BeforeEach
    void setUp() {
        holder = mock(ScrapStatsSnapshotHolder.class);
        scheduler = new ScrapStatsSnapshotScheduler(holder);
    }

    @Test
    @DisplayName("K-1 갱신을 holder에 맡긴다")
    void k1() {
        when(holder.refresh()).thenReturn(new ScrapStatsSnapshot(7, Map.of(), Instant.EPOCH));
        scheduler.refresh();
        verify(holder, times(1)).refresh();
    }

    @Test
    @DisplayName("K-2 갱신이 실패해도 예외를 밖으로 던지지 않는다")
    void k2() {
        when(holder.refresh()).thenThrow(new IllegalStateException("db down"));
        assertThatCode(() -> scheduler.refresh()).doesNotThrowAnyException();
        verify(holder, times(1)).refresh();
    }

    @Test
    @DisplayName("K-3 @Scheduled 설정: 처음 30초 뒤, 끝난 뒤 300초마다")
    void k3() throws NoSuchMethodException {
        Scheduled scheduled = ScrapStatsSnapshotScheduler.class.getMethod("refresh").getAnnotation(Scheduled.class);
        assertThat(scheduled).isNotNull();
        assertThat(scheduled.initialDelay()).isEqualTo(30);
        assertThat(scheduled.fixedDelay()).isEqualTo(300);
        assertThat(scheduled.timeUnit()).isEqualTo(TimeUnit.SECONDS);
        assertThat(scheduled.cron()).isEmpty();
    }
}
