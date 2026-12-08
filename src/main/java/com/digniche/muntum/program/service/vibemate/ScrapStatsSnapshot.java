package com.digniche.muntum.program.service.vibemate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * 모든 사용자(본인 포함)에게 집계 대상에 대해 전체 집계를 미리 센 값을 담아둠 (누가 요청해도 같은 값)
 * - Vibe Mate(취향이 비슷한 유저 정의) 기반 프로그램 추천에 대해 전체 사용자 기준, 스크랩을 하나라도 한 사용자의 수(O)와 프로그램 p를 스크랩한 사용자 수(o_p) 두 값을 얻기 위함
 */
public record ScrapStatsSnapshot(
        long eligibleScrappers,            // O_all: 집계 대상 스크랩을 하나라도 한 전체 사용자 수
        Map<UUID, Long> scrapsByProgram,   // o_p_all: 운영 중(Active)인 프로그램 별 집계 대상 스크랩 수(스크랩 없는 프로그램은 없음)
        Instant computedAt                 // 계산을 마친 시각
) {

    public ScrapStatsSnapshot { // 압축생성자: 변경 방지
        scrapsByProgram = Map.copyOf(scrapsByProgram);
    }
}
