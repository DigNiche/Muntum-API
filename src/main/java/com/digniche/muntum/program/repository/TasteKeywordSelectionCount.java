package com.digniche.muntum.program.repository;

import java.util.UUID;

/**
 * 취향 키워드와 그 키워드를 취향으로 고른 사용자 수
 */
public record TasteKeywordSelectionCount(
    UUID keywordId,
    String name,
    long selectedCount
) { }
