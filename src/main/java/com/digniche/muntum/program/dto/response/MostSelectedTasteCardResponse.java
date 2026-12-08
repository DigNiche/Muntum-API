package com.digniche.muntum.program.dto.response;

/**
 * 취향 키워드 랜덤 카드 한 장: 프로그램과 그 프로그램을 뽑은 키워드
 */
public record MostSelectedTasteCardResponse(
        TasteKeywordProgramCardResponse program,
        FeaturedKeywordResponse featuredKeyword
) { }
