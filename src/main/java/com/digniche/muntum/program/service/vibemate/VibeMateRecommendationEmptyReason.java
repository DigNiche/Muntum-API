package com.digniche.muntum.program.service.vibemate;

/**
 * 취향 메이트 기반의 프로그램 추천 결과가 비었을 때의 이유
 */
public enum VibeMateRecommendationEmptyReason {
    NOT_ENOUGH_TASTE_KEYWORDS, // 내가 설정한 취향 키워드가 N개 미만일 때
    NOT_ENOUGH_VIBEMATE,      // 2단계까지 취향 메이트 확장했지만 유효 스크랩을 가진 취향 메이트가 N명 미만일 때
    NO_CANDIDATES              // 취향 메이트 기반으로 찾은 추천 프로그램 후보가 없음
}
