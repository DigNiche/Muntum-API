package com.digniche.muntum.program.service.mostselectedtaste;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 취향 키워드 순위와 키워드별 후보 프로그램 id.
 * - 취향 키워드 순위: 키워드를 취향으로 고른 사용자가 많은 순(같으면 먼저 등록된 키워드가 앞)
 */
public record MostSelectedTasteSnapshot(
    Instant createdAt,
    List<RankedKeyword> keywords // 순위 순서
) {

    public record RankedKeyword(
        UUID id,
        String name,
        long selectedCount,
        List<UUID> programIds // 비어 있지 않으며 안에서 중복 없음
    ) { }

    @JsonIgnore
    public boolean isEmpty() {
        return keywords.isEmpty();
    }
}
