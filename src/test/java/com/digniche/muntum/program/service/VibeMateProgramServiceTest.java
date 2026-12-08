package com.digniche.muntum.program.service;

import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.dto.response.VibeMateProgramPageResponse;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommendationEmptyReason;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommendationResult;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;

import static com.digniche.muntum.program.service.vibemate.VibeMatePolicy.COUNTED_PROGRAM_STATUS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VibeMateProgramServiceTest {

    @Mock VibeMateRecommender recommender;
    @Mock VibeMateQueryRepository repository;
    @Mock ProgramService programService;
    @InjectMocks VibeMateProgramService service;

    private final Map<UUID, Program> programs = new HashMap<>();

    private Program program(UUID id) {
        Program p = mock(Program.class);
        lenient().when(p.getId()).thenReturn(id);
        programs.put(id, p);
        return p;
    }

    private ProgramCardResponse card(Program p) {
        return new ProgramCardResponse(p.getId(), null, null, null, null, false, null, null, null, null, null,
                null, null, null, null, List.of(), false, false);
    }

    @SuppressWarnings("unchecked")
    private void stubCards() {
        when(programService.toCardResponsePage(any())).thenAnswer(inv ->
                ((Page<Program>) inv.getArgument(0)).map(this::card));
    }

    @SuppressWarnings("unchecked")
    private void stubRepoReversed() {
        when(repository.findProgramsByIdsAndStatus(anyCollection(), eq(COUNTED_PROGRAM_STATUS))).thenAnswer(inv -> {
            List<UUID> ids = new ArrayList<>((Collection<UUID>) inv.getArgument(0));
            Collections.reverse(ids);
            return ids.stream().map(programs::get).filter(Objects::nonNull).toList();
        });
    }

    @ParameterizedTest
    @EnumSource(VibeMateRecommendationEmptyReason.class)
    @DisplayName("V-1 추천이 비면 사유를 그대로 내리고 조회하지 않는다")
    void v1(VibeMateRecommendationEmptyReason reason) {
        UUID u = UUID.randomUUID();
        when(recommender.recommend(u)).thenReturn(VibeMateRecommendationResult.empty(reason));
        VibeMateProgramPageResponse r = service.getSimilarUsersScrapPrograms(u, 0, 10);
        assertThat(r.content()).isEmpty();
        assertThat(r.totalElements()).isZero();
        assertThat(r.emptyReason()).isEqualTo(reason);
        verifyNoInteractions(repository, programService);
    }

    @Test
    @DisplayName("V-2 저장소 순서와 상관없이 추천 순서를 지킨다")
    void v2() {
        UUID u = UUID.randomUUID();
        List<UUID> ids = IntStream.range(0, 3).mapToObj(i -> UUID.randomUUID()).toList();
        ids.forEach(this::program);
        when(recommender.recommend(u)).thenReturn(VibeMateRecommendationResult.recommended(ids));
        stubRepoReversed();
        stubCards();
        VibeMateProgramPageResponse r = service.getSimilarUsersScrapPrograms(u, 0, 10);
        assertThat(r.content()).extracting(ProgramCardResponse::id).containsExactlyElementsOf(ids);
        assertThat(r.totalElements()).isEqualTo(3);
        assertThat(r.emptyReason()).isNull();
    }

    @Test
    @DisplayName("V-3 페이지로 자른다")
    void v3() {
        UUID u = UUID.randomUUID();
        List<UUID> ids = IntStream.range(0, 12).mapToObj(i -> UUID.randomUUID()).toList();
        ids.forEach(this::program);
        when(recommender.recommend(u)).thenReturn(VibeMateRecommendationResult.recommended(ids));
        stubRepoReversed();
        stubCards();
        VibeMateProgramPageResponse r = service.getSimilarUsersScrapPrograms(u, 1, 5);
        assertThat(r.content()).extracting(ProgramCardResponse::id).containsExactlyElementsOf(ids.subList(5, 10));
        assertThat(r.totalElements()).isEqualTo(12);
        assertThat(r.hasNext()).isTrue();
        assertThat(r.page()).isEqualTo(1);
        assertThat(r.size()).isEqualTo(5);
    }

    @Test
    @DisplayName("V-4 범위를 넘은 페이지는 비고 사유는 null")
    void v4() {
        UUID u = UUID.randomUUID();
        List<UUID> ids = IntStream.range(0, 3).mapToObj(i -> UUID.randomUUID()).toList();
        when(recommender.recommend(u)).thenReturn(VibeMateRecommendationResult.recommended(ids));
        stubCards();
        VibeMateProgramPageResponse r = service.getSimilarUsersScrapPrograms(u, 5, 10);
        assertThat(r.content()).isEmpty();
        assertThat(r.totalElements()).isEqualTo(3);
        assertThat(r.emptyReason()).isNull();
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("V-5 그사이 숨겨진 프로그램은 빠진다")
    void v5() {
        UUID u = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID p7 = UUID.randomUUID();
        program(p7);
        when(recommender.recommend(u)).thenReturn(VibeMateRecommendationResult.recommended(List.of(p3, p7)));
        stubRepoReversed();
        stubCards();
        VibeMateProgramPageResponse r = service.getSimilarUsersScrapPrograms(u, 0, 10);
        assertThat(r.content()).extracting(ProgramCardResponse::id).containsExactly(p7);
        assertThat(r.totalElements()).isEqualTo(1);
        assertThat(r.emptyReason()).isNull();
    }
}
