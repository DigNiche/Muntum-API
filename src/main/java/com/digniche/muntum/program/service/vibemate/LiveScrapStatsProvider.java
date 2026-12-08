package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.program.repository.ProgramScrapCount;
import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.*;

/**
 * ScrapStatsProvider 구현체 1. O와 o_p를 요청 시마다 DB에서 count함
 * - 스냅샷이 없을 때(서버 시작 직후, 갱신 실패)의 기본 경로
 */
@Component
@RequiredArgsConstructor
public class LiveScrapStatsProvider implements ScrapStatsProvider {

    private final VibeMateQueryRepository repository;

    @Override
    public long everyoneWithScrap(UUID userId) {
        return repository.countEligibleScrappersExcluding(
                userId, COUNTED_USER_STATUS, EXCLUDED_USER_ROLE, COUNTED_PROGRAM_STATUS);
    }

    @Override
    public Map<UUID, Long> everyoneScrapCounts(UUID userId, Collection<UUID> programIds) {
        if (programIds.isEmpty()) {
            return Map.of();
        }
        return repository.countEligibleScrapsByProgram(programIds, userId, COUNTED_USER_STATUS, EXCLUDED_USER_ROLE)
                .stream()
                .collect(Collectors.toMap(ProgramScrapCount::programId, ProgramScrapCount::scrapCount));
    }
}
