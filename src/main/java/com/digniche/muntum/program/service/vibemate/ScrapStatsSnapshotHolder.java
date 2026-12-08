package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.program.repository.ProgramScrapCount;
import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.*;

/**
 * O와 o_p 스냅샷을 서버 메모리에 하나만 보관
 * - Vibe Mate(취향이 비슷한 유저 정의) 기반 프로그램 추천에 대해 전체 사용자 기준, 스크랩을 하나라도 한 사용자의 수(O)와 프로그램 p를 스크랩한 사용자 수(o_p) 두 값을 얻기 위함
 */
@Component
public class ScrapStatsSnapshotHolder {

    private final VibeMateQueryRepository repository;
    private final Clock clock;
    private final AtomicReference<ScrapStatsSnapshot> snapshot = new AtomicReference<>();  // 스케줄러가 바꾼 값이 요청 스레드에 바로 보이고, 교체가 한 번에 일어남

    @Autowired // 생성자가 2개라 필요
    public ScrapStatsSnapshotHolder(VibeMateQueryRepository repository) {
        this(repository, Clock.systemUTC());
    }

    /**
     * 테스트용: 가짜 시계
     */
    ScrapStatsSnapshotHolder(VibeMateQueryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * 새로운 O_all(스크랩이 하나라도 있는 전체 사용자 수)과 o_p_all(프로그램 p를 스크랩한 전체 사용자 수)으로 스냅샷 덮어쓰기
     * - 실패 시 예외 던지고 이전 스냅샷 그대로 둠
     */
    @Transactional(readOnly = true)
    public ScrapStatsSnapshot refresh() {
        // O_all을 셈
        long scrappers = repository.countAllEligibleScrappers(COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS);
        // o_p_all 셈
        Map<UUID, Long> byProgram = repository.countAllEligibleScrapsByProgram(COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS)
                                              .stream()
                                              .collect(Collectors.toMap(ProgramScrapCount::programId, ProgramScrapCount::scrapCount));
        // 스냅샷 생성
        ScrapStatsSnapshot refreshed = new ScrapStatsSnapshot(scrappers, byProgram, clock.instant());

        // 실패 시 예외가 던져져 set까지 가지 않아, 이전 스냅샷이 그대로 남음
        snapshot.set(refreshed);
        return refreshed;
    }


    /**
     * SNAPSHOT_MAX_AGE 안에 계산된 스냅샷 조회
     */
    public Optional<ScrapStatsSnapshot> current() {
        ScrapStatsSnapshot current = snapshot.get();
        // 스냅샷이 없거나 오래되었으면 빈 값 반환
        if (current == null || Duration.between(current.computedAt(), clock.instant()).compareTo(SNAPSHOT_MAX_AGE) > 0) {
            return Optional.empty();
        }
        return Optional.of(current);
    }
}
