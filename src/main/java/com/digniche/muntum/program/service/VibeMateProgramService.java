package com.digniche.muntum.program.service;

import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.dto.response.VibeMateProgramPageResponse;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommender;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommendationResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.COUNTED_PROGRAM_STATUS;

/**
 * 취향이 비슷한 유저(Vibe Mate) 기반 프로그램 추천 조회 서비스
 * - 순서는 VibeMateRecommender가 결정
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VibeMateProgramService {

    private final VibeMateRecommender recommender;
    private final VibeMateQueryRepository repository;
    private final ProgramService programService;

    public VibeMateProgramPageResponse getSimilarUsersScrapPrograms(UUID userId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        // 추천 결과 전체를 받아 순서대로 정렬된 ID 목록을 꺼냄
        VibeMateRecommendationResult result = recommender.recommend(userId);
        List<UUID> ranked = result.programIds();
        // 추천이 없는 경우
        if (ranked.isEmpty()) {
            return VibeMateProgramPageResponse.of(Page.<ProgramCardResponse>empty(pageable), result.emptyReason());
        }

        // 목록 크기 이하로 제한해 범위 초과 오류 예방
        int from = (int) Math.min(pageable.getOffset(), ranked.size());
        int to = Math.min(from + size, ranked.size());
        List<UUID> pageIds = ranked.subList(from, to);

        List<Program> ordered = List.of();
        if (!pageIds.isEmpty()) { // 범위를 넘은 경우 빈 목록으로 두고 조회하지 않음
            // 이 페이지의 Active 프로그램을 한 번에 조회하고, 추천 순서(pageIds)대로 다시 꺼낼 수 있도록 ID로 찾는 맵으로 만듦
            Map<UUID, Program> byId = repository.findProgramsByIdsAndStatus(pageIds, COUNTED_PROGRAM_STATUS).stream()
                    .collect(Collectors.toMap(Program::getId, Function.identity()));
            // 추천 순서(pageIds)대로 꺼냄. 숨김/삭제된 프로그램은 빠짐
            ordered = pageIds.stream().map(byId::get).filter(Objects::nonNull).toList();
        }
        Page<Program> programPage = new PageImpl<>(ordered, pageable, ranked.size());
        // 결과가 있으면 emptyReason은 null (마지막 페이지를 넘긴 요청도 마찬가지)
        return VibeMateProgramPageResponse.of(programService.toCardResponsePage(programPage), null);
    }
}
