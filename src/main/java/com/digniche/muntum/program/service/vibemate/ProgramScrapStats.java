package com.digniche.muntum.program.service.vibemate;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * [데이터 보관 및 계산] 프로그램별 스크랩 집계 데이터
 * - '취향이 비슷한 유저'가 가진 프로그램 추천 점수 계산에 필요한 데이터(개별 프로그램의 스크랩 집계 데이터) 보관 및 상대적 선호도 비교하기 위한 초과 분자 계산 클래스
 * - 프로그램 ID 및 등록 시각 보관 + 프로그램별 취향 메이트 스크랩 수 및 전체 사용자 스크랩 수 보관 + 초과 분자 계산
 * - vibemateWithScrap (M) 유효한 스크랩이 하나 이상 있는 취향 메이트 수
 * - everyoneWithScrap (O) 유효한 스크랩이 하나 이상 있는 전체 사용자 수, 본인 제외
 * - vibemateCount (m_p) : 특정 프로그램 p를 스크랩한 취향 메이트 수
 * - everyoneCount (o_p) : 특정 프로그램 p를 스크랩한 전체 사용자 수(본인 제외)
 */
public record ProgramScrapStats(
        UUID programId,
        LocalDateTime createdAt, // 프로그램 등록 시각
        long vibemateCount,      // 취향 메이트 중 해당 프로그램을 스크랩한 사용자 수
        long everyoneCount       // 전체 집계 대상 사용자 중 해당 프로그램을 스크랩한 사용자 수
) {

    /**
     * 초과 분자 = m_p × O − o_p × M (숫자 0보다 크면 취향 메이트들이 전체보다 더 많이 스크랩함, 숫자 0과 같으면 취향 메이트 비율과 전체 비율이 같음, 숫자 0보다 작으면 취향 메이트들이 전체보다 덜 스크랩함)
     * - 취향 메이트들의 프로그램 스크랩 비율(m_p/M)과 전체 사용자의 프로그램 스크랩 비율(o_p/O)의 차이를 알고자 함
     * - 추천되는 프로그램은 m_p/M > o_p/O 여야 한다 (쉬운 계산을 위해 양 변에 M * O를 한다)
     * - 초과 비율(m_p/M − o_p/O) × M × O 와 같다. M과 O는 한 단계 안에서 모든 프로그램에 같으므로 부호와 순서가 초과 비율과 같다
     * - M, O는 양수라는 전제하에 함수가 실행되도록 하기 위해서 호출 전, 취향 메이트 수가 충분한지 검사가 필요하다
     *
     */
    public long excessNumerator(long vibemateWithScrap, long everyoneWithScrap) {
        return vibemateCount * everyoneWithScrap - everyoneCount * vibemateWithScrap;
    }
}
