package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.keyword.repository.UserKeywordRepository;
import com.digniche.muntum.program.repository.ProgramScrapCount;
import com.digniche.muntum.program.repository.VibeMateProgramScrapCount;
import com.digniche.muntum.program.repository.VibeMateQueryRepository;
import com.digniche.muntum.programreaction.entity.ReactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class VibeMateRecommenderTest {

    private static final UUID ME = UUID.randomUUID();
    private static final LocalDateTime T = LocalDateTime.of(2026, 11, 1, 12, 0);

    private UserKeywordRepository userKeywordRepository;
    private VibeMateQueryRepository repository;
    private VibeMateRecommender recommender;
    private final Map<UUID, Long> everyoneCounts = new HashMap<>();

    @BeforeEach
    void setUp() {
        userKeywordRepository = mock(UserKeywordRepository.class);
        repository = mock(VibeMateQueryRepository.class);
        recommender = new VibeMateRecommender(userKeywordRepository, repository, new LiveScrapStatsProvider(repository));
        everyoneCounts.clear();
        when(repository.countEligibleScrapsByProgram(anyCollection(), eq(ME), any(), any())).thenAnswer(inv -> {
            Collection<UUID> ids = inv.getArgument(0);
            return ids.stream().map(id -> new ProgramScrapCount(id, everyoneCounts.getOrDefault(id, 0L))).toList();
        });
    }

    // ---- 도우미 ----
    private static List<UUID> randomIds(int n) {
        return IntStream.range(0, n).mapToObj(i -> UUID.randomUUID()).toList();
    }

    private void keywords(int n) {
        when(userKeywordRepository.findActiveKeywordIdsByUserId(ME)).thenReturn(randomIds(n));
    }

    private void keywordMates(List<UUID> ids) {
        when(repository.findVibeMateIds(eq(ME), anyCollection(), anyLong(), any(), any())).thenReturn(ids);
    }

    private void coScrapMates(List<UUID> ids) {
        when(repository.findCoScrapVibeMateIds(eq(ME), anyCollection(), anyLong(), any(), any())).thenReturn(ids);
    }

    private void everyone(long o) {
        when(repository.countEligibleScrappersExcluding(eq(ME), any(), any(), any())).thenReturn(o);
    }

    private static VibeMateProgramScrapCount c(UUID id, long m) {
        return new VibeMateProgramScrapCount(id, T, m);
    }

    @Test
    @DisplayName("M-1 켜진 키워드 1개면 NOT_ENOUGH_TASTE_KEYWORDS, 저장소 호출 없음")
    void m1() {
        keywords(1);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).isEmpty();
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NOT_ENOUGH_TASTE_KEYWORDS);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("M-2 키워드 취향 메이트 2명, 보관함 취향 메이트 없음 → NOT_ENOUGH_VIBEMATE")
    void m2() {
        keywords(3);
        keywordMates(randomIds(2));
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).isEmpty();
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NOT_ENOUGH_VIBEMATE);
        verify(repository, never()).countScrappersAmong(anyCollection(), any());
    }

    @Test
    @DisplayName("M-3 키워드 취향 메이트 3명(M 2), 보관함 취향 메이트는 그중 1명 → NOT_ENOUGH_VIBEMATE")
    void m3() {
        keywords(3);
        List<UUID> mates = randomIds(3);
        keywordMates(mates);
        coScrapMates(List.of(mates.get(0)));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(2L);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NOT_ENOUGH_VIBEMATE);
        verify(repository, times(1)).countScrappersAmong(anyCollection(), any());
        verify(repository, never()).countScrapsByProgramAmong(anyCollection(), any(), anyLong());
    }

    @Test
    @DisplayName("M-4 후보가 모두 내 스크랩 → NO_CANDIDATES, O 안 셈")
    void m4() {
        keywords(3);
        keywordMates(randomIds(3));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L);
        UUID x = UUID.randomUUID();
        when(repository.countScrapsByProgramAmong(anyCollection(), any(), anyLong())).thenReturn(List.of(c(x, 2)));
        when(repository.findMyScrappedProgramIds(ME)).thenReturn(List.of(x));
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).isEmpty();
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NO_CANDIDATES);
        verify(repository, never()).countEligibleScrappersExcluding(any(), any(), any(), any());
    }

    @Test
    @DisplayName("M-5 초과 0 → NO_CANDIDATES")
    void m5() {
        keywords(3);
        keywordMates(randomIds(3));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L);
        UUID x = UUID.randomUUID();
        when(repository.countScrapsByProgramAmong(anyCollection(), any(), anyLong())).thenReturn(List.of(c(x, 3)));
        everyone(6);
        everyoneCounts.put(x, 6L);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).isEmpty();
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NO_CANDIDATES);
    }

    @Test
    @DisplayName("M-6 싫어요한 후보는 빠진다")
    void m6() {
        keywords(3);
        keywordMates(randomIds(3));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L);
        UUID x = UUID.randomUUID();
        UUID y = UUID.randomUUID();
        UUID z = UUID.randomUUID();
        when(repository.countScrapsByProgramAmong(anyCollection(), any(), anyLong())).thenReturn(List.of(c(x, 2), c(y, 2), c(z, 2)));
        when(repository.findMyReactedProgramIds(ME, ReactionType.DISLIKE)).thenReturn(List.of(x));
        everyone(10);
        everyoneCounts.put(y, 2L);
        everyoneCounts.put(z, 2L);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).containsExactlyInAnyOrder(y, z);
        assertThat(r.emptyReason()).isNull();
    }

    @Test
    @DisplayName("M-7 1단계 결과 4개면 2단계를 찾지 않는다")
    void m7() {
        keywords(3);
        keywordMates(randomIds(3));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L);
        List<UUID> xs = randomIds(4);
        List<VibeMateProgramScrapCount> counts = new ArrayList<>();
        xs.forEach(x -> { counts.add(c(x, 2)); everyoneCounts.put(x, 2L); });
        when(repository.countScrapsByProgramAmong(anyCollection(), any(), anyLong())).thenReturn(counts);
        everyone(10);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).hasSize(4).containsExactlyInAnyOrderElementsOf(xs);
        verify(repository, never()).findCoScrapVibeMateIds(any(), anyCollection(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("M-8 키워드 1명 + 보관함 2명 → 2단계만 센다")
    void m8() {
        keywords(3);
        keywordMates(randomIds(1));
        coScrapMates(randomIds(2));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L);
        UUID x = UUID.randomUUID();
        UUID y = UUID.randomUUID();
        when(repository.countScrapsByProgramAmong(anyCollection(), any(), anyLong())).thenReturn(List.of(c(x, 2), c(y, 2)));
        everyoneCounts.put(x, 2L);
        everyoneCounts.put(y, 2L);
        everyone(10);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).containsExactlyInAnyOrder(x, y);
        verify(repository, times(1)).countScrappersAmong(anyCollection(), any());
        verify(repository, times(1)).countScrappersAmong(argThat((Collection<UUID> ids) -> ids.size() == 3), any());
    }

    private UUID[] stage2Setup() {
        keywords(3);
        keywordMates(randomIds(3));
        coScrapMates(randomIds(1));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L, 4L);
        UUID x = UUID.randomUUID();
        UUID y = UUID.randomUUID();
        when(repository.countScrapsByProgramAmong(anyCollection(), any(), anyLong()))
                .thenReturn(List.of(c(x, 2)), List.of(c(x, 3), c(y, 2)));
        everyone(10);
        everyoneCounts.put(x, 2L);
        everyoneCounts.put(y, 2L);
        return new UUID[]{x, y};
    }

    @Test
    @DisplayName("M-9 1단계 결과 뒤에 2단계 결과, O는 1번")
    void m9() {
        UUID[] xy = stage2Setup();
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).containsExactly(xy[0], xy[1]);
        verify(repository, times(1)).countEligibleScrappersExcluding(any(), any(), any(), any());
    }

    @Test
    @DisplayName("M-10 키워드 1명 + 보관함 2명, M 2 → NOT_ENOUGH_VIBEMATE")
    void m10() {
        keywords(3);
        keywordMates(randomIds(1));
        coScrapMates(randomIds(2));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(2L);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NOT_ENOUGH_VIBEMATE);
        verify(repository, never()).countScrapsByProgramAmong(anyCollection(), any(), anyLong());
    }

    @Test
    @DisplayName("M-11 두 단계 모두 후보 0개 → NO_CANDIDATES, 내 제외 목록 안 읽음")
    void m11() {
        keywords(3);
        keywordMates(randomIds(3));
        coScrapMates(randomIds(1));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L, 4L);
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NO_CANDIDATES);
        verify(repository, times(2)).countScrapsByProgramAmong(anyCollection(), any(), anyLong());
        verify(repository, never()).findMyScrappedProgramIds(any());
        verify(repository, never()).findMyReactedProgramIds(any(), any());
    }

    @Test
    @DisplayName("M-12 내 제외 목록은 요청당 1번")
    void m12() {
        UUID[] xy = stage2Setup();
        VibeMateRecommendationResult r = recommender.recommend(ME);
        assertThat(r.programIds()).containsExactly(xy[0], xy[1]);
        verify(repository, times(1)).findMyScrappedProgramIds(ME);
        verify(repository, times(1)).findMyReactedProgramIds(ME, ReactionType.DISLIKE);
    }

    @Test
    @DisplayName("M-13 오래된 O·빈 o_p는 O ≥ M, o_p ≥ m_p로 보정")
    void m13() {
        ScrapStatsProvider stats = mock(ScrapStatsProvider.class);
        VibeMateRecommender withStats = new VibeMateRecommender(userKeywordRepository, repository, stats);
        when(stats.everyoneWithScrap(ME)).thenReturn(2L);
        when(stats.everyoneScrapCounts(eq(ME), anyCollection())).thenReturn(Map.of());
        keywords(3);
        keywordMates(randomIds(3));
        when(repository.countScrappersAmong(anyCollection(), any())).thenReturn(3L);
        UUID x = UUID.randomUUID();
        when(repository.countScrapsByProgramAmong(anyCollection(), any(), anyLong())).thenReturn(List.of(c(x, 2)));
        VibeMateRecommendationResult r = withStats.recommend(ME);
        assertThat(r.programIds()).isEmpty();
        assertThat(r.emptyReason()).isEqualTo(VibeMateRecommendationEmptyReason.NO_CANDIDATES);
        verify(stats, times(1)).everyoneWithScrap(ME);
    }
}
