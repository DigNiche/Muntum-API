package com.digniche.muntum.program.service.vibemate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.SNAPSHOT_INITIAL_DELAY_SECONDS;
import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.SNAPSHOT_REFRESH_SECONDS;

/**
 * O와 o_p 스냅샷 홀더에게 정해진 시간마다 갱신하도록 시키고 결과를 로그(수, 시간)로 남김
 * - Vibe Mate(취향이 비슷한 유저 정의) 기반 프로그램 추천에 대해 전체 사용자 기준, 스크랩을 하나라도 한 사용자의 수(O)와 프로그램 p를 스크랩한 사용자 수(o_p) 두 값을 얻기 위함
 * - @EnableScheduling은 앱 설정에 이미 켜져 있음(MuntumApplication, ScheduleConfig). 여기서 다시 선언하지 않음
 * - 실패해도 예외를 밖으로 던지지 않음. 이전 스냅샷은 SNAPSHOT_MAX_AGE까지 쓰고, 그 뒤에는 요청마다 DB에서 셈
 * - 로그에는 수와 시간만 남김 (사용자 id·프로그램 id 없음)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScrapStatsSnapshotScheduler {

    private static final long SLOW_REFRESH_MS = 1_000;  // 스냅샷 갱신이 이 이상이면 오래 걸린다고 여겨지는 기준 시간(로그 레벨 가르는 기준이 됨)

    private final ScrapStatsSnapshotHolder holder;

    /**
     * 갱신 정기 스케줄링
     */
    @Scheduled(initialDelay = SNAPSHOT_INITIAL_DELAY_SECONDS, fixedDelay = SNAPSHOT_REFRESH_SECONDS, timeUnit = TimeUnit.SECONDS)
    public void refresh() {
        long startNanos = System.nanoTime();  // 시작 시점 기록
        try {
            ScrapStatsSnapshot snapshot = holder.refresh();  // 갱신
            long elapsedMs = elapsedMs(startNanos);  // 갱신에 걸린 시간
            if (elapsedMs >= SLOW_REFRESH_MS) {      // 기준 시간과 비교하여 로그 레벨에 따라 로그로 남김
                log.info("vibemate snapshot refreshed slowly scrappers={} programs={} elapsedMs={}",
                        snapshot.eligibleScrappers(), snapshot.scrapsByProgram().size(), elapsedMs);
            } else {
                log.debug("vibemate snapshot refreshed scrappers={} programs={} elapsedMs={}",
                        snapshot.eligibleScrappers(), snapshot.scrapsByProgram().size(), elapsedMs);
            }
        } catch (RuntimeException e) {  // 실패 시, 로그만 남김. 이전 스냅샷은 홀더에 그대로 남고, fixedDelay 시간만큼 후에 다시 갱신 시도
            log.warn("vibemate snapshot refresh failed elapsedMs={}", elapsedMs(startNanos), e);
        }
    }


    /**
     * 갱신 시간 계산
     */
    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
