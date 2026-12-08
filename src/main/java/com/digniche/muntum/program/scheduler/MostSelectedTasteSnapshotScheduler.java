package com.digniche.muntum.program.scheduler;

import com.digniche.muntum.program.service.ProgramQueryService;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteRefreshResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 취향 키워드 순위와 그 키워드를 가진 프로그램 후보 목록을 미리 계산
 * - 서버를 켤 때(X) 저장된 값이 없으면 첫 요청에(O) 계산
 * - 트랜잭션을 열지 않는다. 열면 Redis에 저장하는 동안에도 DB 연결을 잡을 수 있다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MostSelectedTasteSnapshotScheduler {

    private final ProgramQueryService programQueryService;

    /**
     * 매일 0시, 8시, 16시(한국 시간)에 갱신
     */
    @Scheduled(cron = "0 0 0,8,16 * * *", zone = "Asia/Seoul")
    public void refreshMostSelectedTasteSnapshot() {
        long startNanos = System.nanoTime();
        try {
            MostSelectedTasteRefreshResult result = programQueryService.refreshMostSelectedTasteSnapshot();
            log.info("taste-cards snapshot refreshed keywords={} candidates={} bytes={} elapsedMs={}",
                    result.keywordCount(), result.candidateCount(), result.bytes(), elapsedMs(startNanos));
        } catch (RuntimeException e) {
            log.error("taste-cards snapshot refresh failed elapsedMs={}", elapsedMs(startNanos), e);
        }
    }

    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
