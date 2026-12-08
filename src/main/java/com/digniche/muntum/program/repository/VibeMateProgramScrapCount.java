package com.digniche.muntum.program.repository;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 *  취향 메이트가 담은 프로그램과 담은 취향 메이트 수 투영(Projection)
 *  - SELECT 순서 = 필드 순서
 */
public record VibeMateProgramScrapCount(
        UUID programId,
        LocalDateTime createdAt,
        long vibemateCount
) { }
