package com.digniche.muntum.program.service;

import com.digniche.muntum.program.dto.response.FeaturedKeywordResponse;
import com.digniche.muntum.program.dto.response.MostSelectedTasteCardResponse;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.program.repository.ProgramQueryRepository;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTastePicker;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTastePicker.Pick;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteReader;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteRefreshResult;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotProvider;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** ProgramQueryService의 취향 키워드 랜덤 카드 조회 */
@ExtendWith(MockitoExtension.class)
class ProgramQueryServiceMostSelectedTasteCardsTest {

    @Mock private ProgramQueryRepository programQueryRepository;
    @Mock private ProgramService programService;
    @Mock private MostSelectedTasteSnapshotProvider snapshotProvider;
    @Mock private MostSelectedTasteReader tasteReader;
    @Mock private MostSelectedTastePicker tastePicker;
    @Mock private ProgramImageService programImageService;
    @Mock private MostSelectedTasteSnapshotStore snapshotStore;

    @InjectMocks private ProgramQueryService programQueryService;

    private final UUID k1 = UUID.randomUUID();
    private final UUID k2 = UUID.randomUUID();
    private final UUID p1 = UUID.randomUUID();
    private final UUID p2 = UUID.randomUUID();
    private final UUID p3 = UUID.randomUUID();
    private final List<RankedKeyword> ranked = List.of(
            new RankedKeyword(k1, "조용한", 2, List.of(p1)),
            new RankedKeyword(k2, "감성적인", 1, List.of(p2, p3)));

    @Test
    void 스냅샷이_없거나_비어_있으면_DB를_보지_않고_빈_목록이다() {
        when(snapshotProvider.get()).thenReturn(
                Optional.empty(),
                Optional.of(new MostSelectedTasteSnapshot(Instant.now(), List.of())));

        assertThat(programQueryService.getMostSelectedTasteCards(5)).isEmpty();
        assertThat(programQueryService.getMostSelectedTasteCards(5)).isEmpty();
        verifyNoInteractions(tastePicker, tasteReader, programImageService);
    }

    @Test
    void 죽은_카드가_있으면_살아_있는_카드를_두고_새_id만_다시_확인한다() {
        givenSnapshot();
        when(tastePicker.pick(any(), anyInt(), any(), any(), any())).thenReturn(
                List.of(pick(k1, "조용한", p1), pick(k2, "감성적인", p2)),
                List.of(pick(k1, "조용한", p1), pick(k2, "감성적인", p3)));
        Program first = program(p1);
        Program third = program(p3);
        when(tasteReader.findAlivePrograms(any()))
                .thenReturn(Map.of(p1, first))
                .thenReturn(Map.of(p3, third));

        List<MostSelectedTasteCardResponse> cards = programQueryService.getMostSelectedTasteCards(2);

        assertThat(cards).extracting(card -> card.program().id()).containsExactly(p1, p3);

        ArgumentCaptor<Map<UUID, UUID>> preferred = ArgumentCaptor.captor();
        ArgumentCaptor<Set<UUID>> dead = ArgumentCaptor.captor();
        verify(tastePicker, times(2)).pick(eq(ranked), eq(2), preferred.capture(), dead.capture(), any());
        assertThat(preferred.getAllValues()).containsExactly(Map.of(), Map.of(k1, p1));
        assertThat(dead.getAllValues()).containsExactly(Set.of(), Set.of(p2));

        ArgumentCaptor<Collection<UUID>> ids = ArgumentCaptor.captor();
        verify(tasteReader, times(2)).findAlivePrograms(ids.capture());
        assertThat(ids.getAllValues().get(0)).containsExactly(p1, p2);
        assertThat(ids.getAllValues().get(1)).containsExactly(p3);
    }

    @Test
    void 최대_3번까지만_뽑고_살아_있는_카드만_준다() {
        givenSnapshot();
        when(tastePicker.pick(any(), anyInt(), any(), any(), any())).thenReturn(
                List.of(pick(k1, "조용한", p1), pick(k2, "감성적인", p2)),
                List.of(pick(k1, "조용한", p1), pick(k2, "감성적인", p3)),
                List.of(pick(k1, "조용한", p1), pick(k2, "감성적인", UUID.randomUUID())));
        Program first = program(p1);
        when(tasteReader.findAlivePrograms(any()))
                .thenReturn(Map.of(p1, first))
                .thenReturn(Map.of());

        List<MostSelectedTasteCardResponse> cards = programQueryService.getMostSelectedTasteCards(2);

        assertThat(cards).extracting(card -> card.program().id()).containsExactly(p1);
        verify(tastePicker, times(3)).pick(any(), anyInt(), any(), any(), any());
        verify(tasteReader, times(3)).findAlivePrograms(any());
    }

    @Test
    void 썸네일은_한_번만_조회하고_뽑은_키워드를_함께_준다() {
        givenSnapshot();
        when(tastePicker.pick(any(), anyInt(), any(), any(), any()))
                .thenReturn(List.of(pick(k1, "조용한", p1), pick(k2, "감성적인", p2)));
        Program first = program(p1);
        Program second = program(p2);
        when(tasteReader.findAlivePrograms(any())).thenReturn(Map.of(p1, first, p2, second));
        when(programImageService.getThumbnailMap(List.of(p1, p2))).thenReturn(Map.of(p1, "thumb-1"));

        List<MostSelectedTasteCardResponse> cards = programQueryService.getMostSelectedTasteCards(15);

        assertThat(cards).extracting(MostSelectedTasteCardResponse::featuredKeyword).containsExactly(
                new FeaturedKeywordResponse(k1, "조용한"), new FeaturedKeywordResponse(k2, "감성적인"));
        assertThat(cards).extracting(card -> card.program().thumbnailUrl()).containsExactly("thumb-1", null);
        verify(programImageService, times(1)).getThumbnailMap(any());
        verify(tastePicker, times(1)).pick(any(), anyInt(), any(), any(), any());
    }

    @Test
    void 스냅샷을_DB_조회보다_먼저_가져온다() {
        givenSnapshot();
        when(tastePicker.pick(any(), anyInt(), any(), any(), any())).thenReturn(List.of(pick(k1, "조용한", p1)));
        Program first = program(p1);
        when(tasteReader.findAlivePrograms(any())).thenReturn(Map.of(p1, first));

        programQueryService.getMostSelectedTasteCards(1);

        InOrder order = inOrder(snapshotProvider, tasteReader);
        order.verify(snapshotProvider).get();
        order.verify(tasteReader).findAlivePrograms(any());
    }

    @Test
    void 카드_조회는_트랜잭션_밖에서_실행한다() throws Exception {
        Transactional transactional = ProgramQueryService.class
                .getMethod("getMostSelectedTasteCards", int.class)
                .getAnnotation(Transactional.class);

        assertThat(transactional.propagation()).isEqualTo(Propagation.NOT_SUPPORTED);
    }

    @Test
    void 스냅샷_예외는_그대로_던진다() {
        IllegalStateException failure = new IllegalStateException("db");
        when(snapshotProvider.get()).thenThrow(failure);

        assertThatThrownBy(() -> programQueryService.getMostSelectedTasteCards(5)).isSameAs(failure);
        verifyNoInteractions(tastePicker, tasteReader, programImageService);
    }

    @Test
    void 모두_죽었으면_썸네일을_조회하지_않고_빈_목록이다() {
        givenSnapshot();
        when(tastePicker.pick(any(), anyInt(), any(), any(), any()))
                .thenReturn(List.of(pick(k1, "조용한", p1)), List.of());
        when(tasteReader.findAlivePrograms(any())).thenReturn(Map.of());

        assertThat(programQueryService.getMostSelectedTasteCards(5)).isEmpty();
        verify(tasteReader, times(1)).findAlivePrograms(any());
        verify(programImageService, never()).getThumbnailMap(any());
    }

    // ---- 정기 갱신 ----

    @Test
    void 갱신은_계산_메모리_교체_저장_순서이고_개수와_크기를_돌려준다() {
        MostSelectedTasteSnapshot snapshot = new MostSelectedTasteSnapshot(Instant.now(), ranked);
        when(tasteReader.calculateSnapshot()).thenReturn(snapshot);
        when(snapshotStore.save(snapshot)).thenReturn(123);

        MostSelectedTasteRefreshResult result = programQueryService.refreshMostSelectedTasteSnapshot();

        assertThat(result).isEqualTo(new MostSelectedTasteRefreshResult(2, 3, 123));
        InOrder order = inOrder(tasteReader, snapshotProvider, snapshotStore);
        order.verify(tasteReader).calculateSnapshot();
        order.verify(snapshotProvider).replaceMemory(snapshot);
        order.verify(snapshotStore).save(snapshot);
        verify(snapshotProvider, never()).get();
    }

    @Test
    void 저장에_실패해도_메모리는_이미_새_값이고_예외를_던진다() {
        MostSelectedTasteSnapshot snapshot = new MostSelectedTasteSnapshot(Instant.now(), ranked);
        RedisConnectionFailureException failure = new RedisConnectionFailureException("down");
        when(tasteReader.calculateSnapshot()).thenReturn(snapshot);
        when(snapshotStore.save(snapshot)).thenThrow(failure);

        assertThatThrownBy(() -> programQueryService.refreshMostSelectedTasteSnapshot()).isSameAs(failure);

        verify(snapshotProvider).replaceMemory(snapshot);
    }

    @Test
    void 계산에_실패하면_메모리와_저장소를_건드리지_않는다() {
        IllegalStateException failure = new IllegalStateException("db");
        when(tasteReader.calculateSnapshot()).thenThrow(failure);

        assertThatThrownBy(() -> programQueryService.refreshMostSelectedTasteSnapshot()).isSameAs(failure);

        verifyNoInteractions(snapshotProvider, snapshotStore);
    }

    @Test
    void 갱신도_트랜잭션_밖에서_실행한다() throws Exception {
        Transactional transactional = ProgramQueryService.class
                .getMethod("refreshMostSelectedTasteSnapshot")
                .getAnnotation(Transactional.class);

        assertThat(transactional.propagation()).isEqualTo(Propagation.NOT_SUPPORTED);
    }

    private void givenSnapshot() {
        when(snapshotProvider.get()).thenReturn(Optional.of(new MostSelectedTasteSnapshot(Instant.now(), ranked)));
    }

    private static Pick pick(UUID keywordId, String name, UUID programId) {
        return new Pick(keywordId, name, programId);
    }

    private static Program program(UUID id) {
        Program program = Program.builder()
                .title("프로그램")
                .programType(ProgramType.EXHIBITION)
                .description("소개")
                .free(true)
                .venueName("장소")
                .address("주소")
                .latitude(new BigDecimal("37.5"))
                .longitude(new BigDecimal("127.0"))
                .build();
        ReflectionTestUtils.setField(program, "id", id);
        return program;
    }
}
