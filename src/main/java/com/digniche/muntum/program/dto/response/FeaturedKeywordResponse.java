package com.digniche.muntum.program.dto.response;

import java.util.UUID;

/**
 * 카드를 뽑은 취향 키워드
 */
public record FeaturedKeywordResponse(
        UUID id,
        String name
) { }
