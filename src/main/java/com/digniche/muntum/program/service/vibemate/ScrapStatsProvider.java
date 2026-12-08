package com.digniche.muntum.program.service.vibemate;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * 전체 사용자 쪽 집계 숫자(O, o_p)를 어디에서 가져올지 가리는 이음새
 * - LiveScrapStatsProvider: 요청마다 DB에서 센다
 * - SnapshotScrapStatsProvider(@Primary): 정기 스냅샷을 쓰고, 스냅샷이 없거나 오래됐으면 Live로 센다
 * - 돌려준 값은 보정 전 값이다. O ≥ M, o_p ≥ m_p 보정은 VibeMateRecommender가 한다
 */
public interface ScrapStatsProvider {

    /**
     * 나(userId)를 뺀 집계 대상 스크랩 사용자 수 (O)
     */
    long everyoneWithScrap(UUID userId);


    /**
     * 주어진 프로그램별로 스크랩한 전체 사용자(나(userId)를 뺀 집계 대상) 수 (o_p)
     * - programIds에는 내가 스크랩한 프로그램 없음(호출 전에 제외됨)
     * - 스크랩이 하나도 없는 프로그램 없음
     */
    Map<UUID, Long> everyoneScrapCounts(UUID userId, Collection<UUID> programIds);
}
