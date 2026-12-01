package com.digniche.muntum.program.service;

import com.digniche.muntum.global.PageResponse;
import com.digniche.muntum.program.dto.response.FeaturedKeywordResponse;
import com.digniche.muntum.program.dto.response.MostSelectedTasteCardResponse;
import com.digniche.muntum.program.dto.response.TasteKeywordProgramCardResponse;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.repository.ProgramQueryRepository;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTastePicker;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTastePicker.Pick;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteReader;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteRefreshResult;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotProvider;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotStore;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 프로그램 조회 서비스
 * - 목적별(섹션별) 프로그램 조회
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgramQueryService {

    // 뽑은 프로그램이 그사이 죽었을 때 다시 뽑는 횟수(최초 선택 포함)
    private static final int MAX_PICK_ATTEMPTS = 3;

    private final ProgramQueryRepository programQueryRepository;
    private final ProgramService programService;
    private final MostSelectedTasteSnapshotProvider snapshotProvider;
    private final MostSelectedTasteReader tasteReader;
    private final MostSelectedTastePicker tastePicker;
    private final ProgramImageService programImageService;
    private final MostSelectedTasteSnapshotStore snapshotStore;


    /**
     * 취향 키워드 랜덤 카드 조회
     * - 많이 선택된 취향 키워드 순서대로, 키워드마다 운영 중인 프로그램 하나를 랜덤으로 준다
     * - Redis를 기다리는 동안 DB 트랜잭션을 잡지 않도록 트랜잭션 밖에서 실행한다
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<MostSelectedTasteCardResponse> getMostSelectedTasteCards(int size) {
        Optional<MostSelectedTasteSnapshot> found = snapshotProvider.get(); // 어떤 DB 조회보다 먼저
        if (found.isEmpty() || found.get().isEmpty()) {
            return List.of();
        }
        List<RankedKeyword> ranked = found.get().keywords();

        Map<UUID, UUID> preferred = Map.of();       // 키워드 id -> 살아 있다고 확인된 프로그램 id
        Set<UUID> dead = new HashSet<>();
        Map<UUID, Program> alive = new HashMap<>(); // 시도 사이에 누적
        List<Pick> picks = List.of();
        for (int attempt = 0; attempt < MAX_PICK_ATTEMPTS; attempt++) {
            picks = tastePicker.pick(ranked, size, preferred, Set.copyOf(dead), ThreadLocalRandom.current());
            List<UUID> newIds = picks.stream().map(Pick::programId).filter(id -> !alive.containsKey(id)).toList();
            if (newIds.isEmpty()) { break; }

            Map<UUID, Program> confirmed = tasteReader.findAlivePrograms(newIds); // 새로 뽑힌 것만 확인
            alive.putAll(confirmed);
            newIds.stream().filter(id -> !confirmed.containsKey(id)).forEach(dead::add);
            if (confirmed.size() == newIds.size()) {
                break;
            }
            preferred = picks.stream()
                    .filter(pick -> alive.containsKey(pick.programId()))
                    .collect(Collectors.toUnmodifiableMap(Pick::keywordId, Pick::programId));
        }

        List<Pick> cards = picks.stream().filter(pick -> alive.containsKey(pick.programId())).toList();
        if (cards.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> thumbnails = programImageService.getThumbnailMap(cards.stream().map(Pick::programId).toList());
        return cards.stream()
                .map(pick -> new MostSelectedTasteCardResponse(
                        TasteKeywordProgramCardResponse.from(alive.get(pick.programId()), thumbnails.get(pick.programId())),
                        new FeaturedKeywordResponse(pick.keywordId(), pick.keywordName())))
                .toList();
    }

    /**
     * 취향 키워드 순위와 키워드와 연결된 프로그램 후보 목록을 새로 계산해 서버 메모리와 Redis를 바꾼다
     * - 저장보다 메모리 교체가 먼저. Redis 저장이 실패해도 이 서버는 새 값을 쓴다
     * - 실패는 잡지 않는다. 호출하는 스케줄러가 로그를 남긴다
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MostSelectedTasteRefreshResult refreshMostSelectedTasteSnapshot() {
        MostSelectedTasteSnapshot snapshot = tasteReader.calculateSnapshot();
        snapshotProvider.replaceMemory(snapshot);
        int bytes = snapshotStore.save(snapshot);

        int candidateCount = snapshot.keywords().stream().mapToInt(keyword -> keyword.programIds().size()).sum();
        return new MostSelectedTasteRefreshResult(snapshot.keywords().size(), candidateCount, bytes);
    }

    /**
     * 많이 선택된 취향 키워드 순 프로그램 목록 조회
     */
    public PageResponse<ProgramCardResponse> getMostSelectedTastePrograms(Pageable pageable) {
        // 정렬(순서)은 쿼리에서 정해지므로 요청의 Pageable sort는 무시한다
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        Page<Program> programPage = programQueryRepository.findProgramsOrderByMostSelectedTasteKeyword(unsorted);
        return PageResponse.from(programService.toCardResponsePage(programPage));
    }

    /**
     * 스크랩 많은 순 프로그램 목록 조회
     * - 운영 중(ACTIVE) 프로그램만 보여 준다
     */
    public PageResponse<ProgramCardResponse> getProgramsByMostScrapped(Pageable pageable) {
        // 정렬(순서)은 쿼리에서 정해지므로 요청의 Pageable sort는 무시한다
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        Page<Program> programPage = programQueryRepository.findProgramsOrderByScrapCount(
                ProgramService.ACTIVE_ONLY,
                unsorted
        );
        return PageResponse.from(programService.toCardResponsePage(programPage));
    }
}
