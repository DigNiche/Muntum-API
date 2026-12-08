package com.digniche.muntum.program.repository;

import java.util.UUID;

/**
 * 프로그램별 스크랩 수 투영(Projection)
 * - SELECT 순서 = 필드 순서
 */
public record ProgramScrapCount(
        UUID programId,
        long scrapCount
) { }
