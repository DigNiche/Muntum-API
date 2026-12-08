package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.*;

/**
 * O와 o_p를 정기 스냅샷에서 가져온다. 스냅샷이 없거나 오래됐으면 LiveScrapStatsProvider로 센다
 * - Vibe Mate(취향이 비슷한 유저 정의) 기반 프로그램 추천에 대해 전체 사용자 기준, 스크랩을 하나라도 한 사용자의 수(O)와 프로그램 p를 스크랩한 사용자 수(o_p) 두 값을 얻기 위함
 * - 스냅샷에 없는 후보(스냅샷 뒤에 공개됐거나 그때 스크랩이 없던 프로그램)는 그것만 DB에서 센다
 */
@Primary // 구현체 중 우선 순위
@Component
@RequiredArgsConstructor
public class SnapshotScrapStatsProvider implements ScrapStatsProvider {

    private final ScrapStatsSnapshotHolder holder;    // 스냅샷 보관함
    private final LiveScrapStatsProvider live;        // 대체 수단: DB에서 직접 셈
    private final VibeMateQueryRepository repository;

    /**
     * O 구하기
     * - O = O_all에서 나를 뺀 값 = O_all - (내가 집계 대상 스크랩 사용자면 1)
     * - 0보다 작아지지 않음
     */
    @Override
    public long everyoneWithScrap(UUID userId) {
        // 유효한 스냅샷 가져오기
        Optional<ScrapStatsSnapshot> snapshot = holder.current();
        if (snapshot.isEmpty()) {
            return live.everyoneWithScrap(userId);
        }
        // 내 집계 대상 스크랩 수를 세어 하나라도 있으면 1, 없으면 0
        long mine = repository.countMyEligibleScraps(
                userId, COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS) > 0 ? 1 : 0;
        // O = O_all - mine
        return Math.max(snapshot.get().eligibleScrappers() - mine, 0);
    }


    /**
     * o_p 구하기
     * - o_p = o_p_all에서 나를 뺀 값이지만, 후보에는 내가 스크랩한 프로그램이 없으므로 o_p_all을 그대로 씀
     * - 후보 프로그램별 o_p를 {프로그램 id: 수}로 반환
     */
    @Override
    public Map<UUID, Long> everyoneScrapCounts(UUID userId, Collection<UUID> programIds) {
        // 유효한 스냅샷 가져오기
        Optional<ScrapStatsSnapshot> snapshot = holder.current();
        if (snapshot.isEmpty()) {
            return live.everyoneScrapCounts(userId, programIds);
        }
        // 결과
        Map<UUID, Long> counts = new HashMap<>();
        // 스냅샷에 없어서 따로 세야 할 ID 목록
        List<UUID> missing = new ArrayList<>();
        for (UUID programId : programIds) {
            Long count = snapshot.get().scrapsByProgram().get(programId);
            if (count == null) {
                missing.add(programId);
            } else {
                counts.put(programId, count);
            }
        }
        // 없는 것만 모아서 한 번에 DB에서 직접 셈
        if (!missing.isEmpty()) {
            counts.putAll(live.everyoneScrapCounts(userId, missing));
        }
        return counts;
    }
}
