package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.keyword.repository.UserKeywordRepository;
import com.digniche.muntum.program.repository.VibeMateProgramScrapCount;
import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import com.digniche.muntum.programreaction.entity.ReactionType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.*;

/**
 * 취향 메이트가 전체 사용자보다 더 많이 담은 Active 프로그램 목록 정렬
 * - 1단계: 켜진 취향 키워드가 N개 이상 겹치는 취향 메이트
 * - 2단계: 1단계 결과가 EXPANSION_THRESHOLD개 미만이면, 나와 같은 프로그램을 N개 이상 스크랩한 사용자를 1단계 취향 메이트에 더해 다시 센다.
 *          1단계 결과에 없는 프로그램만 1단계 결과 뒤에 붙인다. 정렬은 단계 안에서만 한다
 * - 취향 메이트·M·m_p·내 제외 목록은 요청마다 읽기 전용 트랜잭션 하나에서 센다.
 *   O·o_p는 ScrapStatsProvider(기본: 정기 스냅샷, 없으면 DB)에서 받고 O ≥ M, o_p ≥ m_p로 보정한다
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VibeMateRecommender {

    private final UserKeywordRepository userKeywordRepository;
    private final VibeMateQueryRepository repository;
    private final ScrapStatsProvider scrapStats;

    public VibeMateRecommendationResult recommend(UUID userId) {
        // 나의 취향 키워드(Active). MIN_SHARED_TASTE_KEYWORDS개 미만이면 스크랩이 있어도 2단계로 가지 않는다
        List<UUID> myKeywordIds = userKeywordRepository.findActiveKeywordIdsByUserId(userId);
        if (myKeywordIds.size() < MIN_SHARED_TASTE_KEYWORDS) {
            return done(VibeMateRecommendationResult.empty(VibeMateRecommendationEmptyReason.NOT_ENOUGH_TASTE_KEYWORDS), null, null);
        }
        EveryoneWithScrap everyoneWithScrap = new EveryoneWithScrap(userId);
        MyExclusions myExclusions = new MyExclusions(userId);

        // 1단계 키워드 취향 메이트: 키워드가 MIN_SHARED_TASTE_KEYWORDS개 이상 겹치는 사용자들 조회
        List<UUID> keywordVibemates = repository.findVibeMateIds(userId, myKeywordIds, MIN_SHARED_TASTE_KEYWORDS, COUNTED_USER_STATUS, EXCLUDED_USER_ROLE);
        // 1차 후보 프로그램 목록
        StageResult first = rankStage(userId, keywordVibemates, Set.of(), everyoneWithScrap, myExclusions);
        if (first.programIds().size() >= EXPANSION_THRESHOLD) {
            return done(VibeMateRecommendationResult.recommended(first.programIds()), first, null);
        }

        // 2단계: 1단계 키워드 취향 메이트들 + 2단계 같은 프로그램 2개 이상 스크랩한 사용자
        Set<UUID> expandedVibemates = new LinkedHashSet<>(keywordVibemates);
        expandedVibemates.addAll(repository.findCoScrapVibeMateIds(userId, SHARED_SCRAP_PROGRAM_STATUSES, MIN_SHARED_SCRAPS, COUNTED_USER_STATUS, EXCLUDED_USER_ROLE));
        // 확장된 취향 메이트 수 = 1단계 키워드 취향 메이트 수, 즉 집단 크기가 늘어난 사람이 없으면 결과가 같으니 null로 두고 계산을 건너뜀
        StageResult second = expandedVibemates.size() == keywordVibemates.size()
                ? null
                : rankStage(userId, expandedVibemates, new HashSet<>(first.programIds()), everyoneWithScrap, myExclusions);

        // 1단계 결과 뒤에 2단계 결과 합치기
        List<UUID> combined = new ArrayList<>(first.programIds());
        if (second != null) {
            combined.addAll(second.programIds());
        }

        // 합친 결과가 MIN_FINAL_MATCHED_PROGRAMS개 이상이면 추천 결과로 반환
        if (combined.size() >= MIN_FINAL_MATCHED_PROGRAMS) {
            return done(VibeMateRecommendationResult.recommended(combined), first, second);
        }

        // 비었을 때 이유 판단: 어느 단계에서든 스크랩 있는 취향 메이트가 충분했으면 후보 없음, 아니면 취향 메이트 부족
        boolean enoughVibemates = first.enoughVibemates() || (second != null && second.enoughVibemates());

        VibeMateRecommendationEmptyReason reason = enoughVibemates
                ? VibeMateRecommendationEmptyReason.NO_CANDIDATES
                : VibeMateRecommendationEmptyReason.NOT_ENOUGH_VIBEMATE;
        return done(VibeMateRecommendationResult.empty(reason), first, second);
    }

    /**
     * 한 단계(1단계 또는 2단계)의 취향 메이트 집단 하나로 점수를 계산(m_p와 M을 COUNT)한 결과를 필터링 및 정렬
     * @param alreadyRanked 앞 단계 결과. 이 단계 후보에서 제외함
     */
    private StageResult rankStage(UUID userId, Collection<UUID> vibemateIds, Set<UUID> alreadyRanked,
                                  EveryoneWithScrap everyoneWithScrap, MyExclusions myExclusions) {

        // 취향 메이트가 MIN_VIBEMATE_WITH_SCRAP명 미만이면 중단: 사람이 너무 적으면 특정인의 보관함이 드러날 위험 있음
        if (vibemateIds.size() < MIN_VIBEMATE_WITH_SCRAP) {
            return StageResult.notEnoughVibemates(vibemateIds.size(), 0);
        }
        // M(스크랩이 있는 취향 메이트 수)을 세고 MIN_VIBEMATE_WITH_SCRAP명 미만이면 중단: 취향 메이트가 기준 수를 초과해도 스크랩 한 사람이 적으면 통계가 약할 위험 있음
        long vibemateWithScrap = repository.countScrappersAmong(vibemateIds, COUNTED_PROGRAM_STATUS);
        if (vibemateWithScrap < MIN_VIBEMATE_WITH_SCRAP) {
            return StageResult.notEnoughVibemates(vibemateIds.size(), vibemateWithScrap);
        }

        // 취향 메이트 MIN_VIBEMATE_SCRAPPERS_PER_PROGRAM명 이상이 담은 Active 프로그램(m_p). 앞 단계 결과/내 스크랩/내 싫어요는 제외
        List<VibeMateProgramScrapCount> vibemateCounts = repository.countScrapsByProgramAmong(
                        vibemateIds, COUNTED_PROGRAM_STATUS, MIN_VIBEMATE_SCRAPPERS_PER_PROGRAM)
                .stream()
                .filter(c -> !alreadyRanked.contains(c.programId()))
                .toList();
        if (vibemateCounts.isEmpty()) {  // 후보가 없으면 중단
            return StageResult.ranked(vibemateIds.size(), vibemateWithScrap, List.of());
        }

        // 내가 스크랩한 것, 싫어요한 것을 후보에서 제외
        Set<UUID> excluded = myExclusions.get();
        List<VibeMateProgramScrapCount> remaining = vibemateCounts.stream()
                .filter(c -> !excluded.contains(c.programId()))
                .toList();
        if (remaining.isEmpty()) {  // 남은 게 없으면 중단
            return StageResult.ranked(vibemateIds.size(), vibemateWithScrap, List.of());
        }

        // 전체(O, o_p). 스냅샷이 오래돼도 O ≥ M, o_p ≥ m_p가 되게 보정(취향 메이트는 전체의 일부라 값이 작을 수 있음. 낡은 스냅샷 대비)
        long everyone = Math.max(everyoneWithScrap.get(), vibemateWithScrap);
        Map<UUID, Long> everyoneCounts = scrapStats.everyoneScrapCounts(
                userId, remaining.stream().map(VibeMateProgramScrapCount::programId).toList());

        // 프로그램마다 ProgramScrapStats를 만들고 rank로 전달
        List<ProgramScrapStats> stats = remaining.stream()
                .map(c -> new ProgramScrapStats(c.programId(), c.createdAt(), c.vibemateCount(),
                        Math.max(everyoneCounts.getOrDefault(c.programId(), 0L), c.vibemateCount())))
                .toList();

        return StageResult.ranked(vibemateIds.size(), vibemateWithScrap,
                VibeMateScorer.rank(stats, vibemateWithScrap, everyone));
    }


    // 개인을 알아볼 수 있는 값(사용자 id·프로그램 id)은 남기지 않는다. 수만 남긴다
    private VibeMateRecommendationResult done(VibeMateRecommendationResult result, StageResult first, StageResult second) {
        log.debug("vibemate emptyReason={} results={} stage1={} stage2={}",
                result.emptyReason(), result.programIds().size(), summary(first), summary(second));
        return result;
    }

    private static String summary(StageResult stage) {
        if (stage == null) {
            return "skipped";
        }
        return "vibemates=" + stage.vibemates() + " vibemateWithScrap=" + stage.vibemateWithScrap()
                + " results=" + stage.programIds().size();
    }

    /*******************************************************************************************************************/

    /**
     * 한 단계의 결과. enoughVibemates가 false면 그 단계는 후보를 세지 않았다
     */
    private record StageResult(
            boolean enoughVibemates,
            long vibemates,
            long vibemateWithScrap,
            List<UUID> programIds
    ) {

        static StageResult notEnoughVibemates(long vibemates, long vibemateWithScrap) {
            return new StageResult(false, vibemates, vibemateWithScrap, List.of());
        }

        static StageResult ranked(long vibemates, long vibemateWithScrap, List<UUID> programIds) {
            return new StageResult(true, vibemates, vibemateWithScrap, programIds);
        }
    }


    /**
     * 나를 뺀 집계 대상 스크랩 사용자 수(O, 보정 전). 필요할 때 처음 한 번만 받는다
     */
    private final class EveryoneWithScrap {
        private final UUID userId;
        private Long value;

        private EveryoneWithScrap(UUID userId) {
            this.userId = userId;
        }

        long get() {
            if (value == null) {
                value = scrapStats.everyoneWithScrap(userId);
            }
            return value;
        }
    }

    /*******************************************************************************************************************/

    /**
     * 추천에서 뺄 내 프로그램: 내가 스크랩한 것 전체(상태 무관) + 내가 싫어요한 것 전체
     * - 후보 IN 목록 없이 내 것만 읽는다. 필요할 때 처음 한 번만 읽고 두 단계가 함께 쓴다
     */
    private final class MyExclusions {
        private final UUID userId;
        private Set<UUID> value;

        private MyExclusions(UUID userId) {
            this.userId = userId;
        }

        Set<UUID> get() {
            if (value == null) {
                Set<UUID> ids = new HashSet<>(repository.findMyScrappedProgramIds(userId));
                ids.addAll(repository.findMyReactedProgramIds(userId, ReactionType.DISLIKE));
                value = ids;
            }
            return value;
        }
    }
}
