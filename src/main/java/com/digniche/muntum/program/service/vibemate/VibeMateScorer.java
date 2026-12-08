package com.digniche.muntum.program.service.vibemate;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * [조건 검증 및 순위 결정] '취향이 비슷한 유저'가 가진 프로그램 추천 단계 중 한 단계에서의 추천 조검 검증 및 정렬
 * - 프로그램별 스크랩 통계 데이터를 전달받아 추천 조건을 충족하는 프로그램을 선별하여, 정해진 우선순위에 따라 정렬한 프로그램 ID 목록 반환
 * - 프로그램당 최소 메이트 스크랩 수 검증 + 초과 분자 양수 여부 검증 + 추천 우선 순위 결정 + 정렬된 프로그램 ID 반환
 */
public final class VibeMateScorer {

    private VibeMateScorer() { }

    /**
     * 추천할 프로그램 선별 및 순위 결정
     */
    public static List<UUID> rank(List<ProgramScrapStats> stats, long vibemateWithScrap, long everyoneWithScrap) {
        // 정렬 기준 정의
        Comparator<ProgramScrapStats> order =
                Comparator
                        // 1. 취향 메이트 스크랩 수 내림차순
                            // 비교 결과가 같을 경우 아래 기준으로 정렬
                        .comparingLong(ProgramScrapStats::vibemateCount).reversed()
                        // 2. 전체 사용자 대비 취향 메이트가 해당 프로그램을 상대적으로 얼마나 많이 스크랩했는지 = 초과 분자. 내림차순
                            // 첫번째 기준 vibemateCount가 같을 경우, 예를 들어 두 프로그램을 스크랩한 취향 메이트 수가 동일할 때 전체 사용자에 비해 취향 메이트의 더 높은 선호를 받는 프로그램 우선
                            // 그러나 초과 분자가 더 크더라도 취향 메이트 스크랩 수가 적으면 첫번째 기준에서 밀려난다
                            // 비교 결과가 같을 경우 아래 기준으로 정렬
                        .thenComparing(Comparator.comparingLong(
                                (ProgramScrapStats s) -> s.excessNumerator(vibemateWithScrap, everyoneWithScrap)).reversed())
                        // 3. 프로그램 등록 시각 내림차순
                            // 비교 결과가 같을 경우 아래 기준으로 정렬
                        .thenComparing(ProgramScrapStats::createdAt, Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder()))
                        // 4. 프로그램 ID -> 문자열로 변환한 값의 내림차순
                        .thenComparing((ProgramScrapStats s) -> s.programId().toString(), Comparator.reverseOrder());

        // 필터링 기준 정의
        return stats.stream()
                        // 1. 프로그램을 스크랩한 취향 메이트 수가 정책에서 정한 최소 인원 보다 같거나 큰 프로그램만 필터링
                        .filter(s -> s.vibemateCount() >= VibeMatePolicy.MIN_VIBEMATE_SCRAPPERS_PER_PROGRAM)
                        // 2. 전체 사용자보다 취향 메이트의 스크랩 비율이 높은 프로그램만 필터링 (초과분자가 양수인 것만 남김)
                        .filter(s -> s.excessNumerator(vibemateWithScrap, everyoneWithScrap) > 0)
                        // 앞에서 정의한 정렬 기준 적용
                        .sorted(order)
                        // 추천된 프로그램 ID들만 추출
                        .map(ProgramScrapStats::programId)
                        .toList();
    }
}
