package com.digniche.muntum.program.service.vibemate;

import java.util.List;
import java.util.UUID;

/**
 * 취향 메이트 기반 추천 프로그램 최종 결과
 */
public record VibeMateRecommendationResult(
        List<UUID> programIds,
        VibeMateRecommendationEmptyReason emptyReason   // programIds가 비어있을 때만 값을 가짐
) {

    public static VibeMateRecommendationResult recommended(List<UUID> programIds) {
        return new VibeMateRecommendationResult(List.copyOf(programIds), null);
    }

    public static VibeMateRecommendationResult empty(VibeMateRecommendationEmptyReason emptyReason) {
        return new VibeMateRecommendationResult(List.of(), emptyReason);
    }
}
