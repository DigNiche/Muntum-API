package com.digniche.muntum.program.dto.response;

import com.digniche.muntum.program.service.vibemate.VibeMateRecommendationEmptyReason;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * 취향이 비슷한 유저(Vibe Mate) 기반 프로그램 추천 조회 섹션 응답 DTO
 */
public record VibeMateProgramPageResponse(
        List<ProgramCardResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        boolean hasPrevious,
        boolean hasNext,
        @JsonInclude(JsonInclude.Include.ALWAYS) VibeMateRecommendationEmptyReason emptyReason
) {
    public static VibeMateProgramPageResponse of(Page<ProgramCardResponse> page,VibeMateRecommendationEmptyReason emptyReason) {
        return new VibeMateProgramPageResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                page.hasPrevious(),
                page.hasNext(),
                emptyReason
        );
    }
}
