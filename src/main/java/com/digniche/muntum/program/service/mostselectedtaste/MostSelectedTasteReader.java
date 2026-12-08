package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.repository.TasteKeywordProgram;
import com.digniche.muntum.program.repository.TasteKeywordSelectionCount;
import com.digniche.muntum.program.repository.ProgramQueryRepository;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 취향 키워드 순위에 맞는 프로그램 찾기에 필요한 DB 조회.
 * - 서비스는 트랜잭션 밖에서 돌기 때문에, 짧은 읽기 트랜잭션을 여는 별도 Bean으로 둔다.
 */
@Component
@RequiredArgsConstructor
public class MostSelectedTasteReader {

    private final ProgramQueryRepository programQueryRepository;

    /**
     * 취향 키워드 순위와 키워드별 후보를 계산
     * - 후보가 없는 키워드는 담지 않음
     */
    @Transactional(readOnly = true)
    public MostSelectedTasteSnapshot calculateSnapshot() {
        List<TasteKeywordSelectionCount> ranking = programQueryRepository.findKeywordSelectionRanking();
        if (ranking.isEmpty()) {
            return new MostSelectedTasteSnapshot(Instant.now(), List.of());
        }

        List<UUID> keywordIds = ranking.stream().map(TasteKeywordSelectionCount::keywordId).toList();
        Map<UUID, Set<UUID>> candidates = new HashMap<>();
        List<TasteKeywordProgram> programCandidates = programQueryRepository.findMostSelectedTasteCandidates(keywordIds, ProgramStatus.ACTIVE);
        for (TasteKeywordProgram row : programCandidates) {
            candidates.computeIfAbsent(row.keywordId(), id -> new LinkedHashSet<>()).add(row.programId());
        }

        List<RankedKeyword> keywords = new ArrayList<>();
        for (TasteKeywordSelectionCount keyword : ranking) {
            Set<UUID> programIds = candidates.get(keyword.keywordId());
            if (programIds != null) {
                keywords.add(new RankedKeyword(keyword.keywordId(), keyword.name(), keyword.selectedCount(), List.copyOf(programIds)));
            }
        }
        return new MostSelectedTasteSnapshot(Instant.now(), keywords);
    }


    /**
     * 주어진 id 중 지금도 운영 중이고 삭제되지 않은 프로그램
     */
    @Transactional(readOnly = true)
    public Map<UUID, Program> findAlivePrograms(Collection<UUID> ids) {
        if (ids.isEmpty()) { return Map.of(); }
        return programQueryRepository.findAliveByIds(ids, ProgramStatus.ACTIVE).stream()
                .collect(Collectors.toMap(Program::getId, Function.identity()));
    }
}
