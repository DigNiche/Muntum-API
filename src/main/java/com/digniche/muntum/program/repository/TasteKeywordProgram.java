package com.digniche.muntum.program.repository;

import java.util.UUID;

/**
 * 취향 키워드와 그 키워드가 연결된 프로그램의 id
 */
public record TasteKeywordProgram(
    UUID keywordId,
    UUID programId
) { }
