package com.digniche.muntum.program.service.vibemate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class VibeMateScorerTest {

    private static UUID id(int n) {
        return new UUID(0L, n);
    }

    private static LocalDateTime at(int month, int day) {
        return LocalDateTime.of(2026, month, day, 12, 0);
    }

    private static ProgramScrapStats stats(UUID id, LocalDateTime createdAt, long m, long o) {
        return new ProgramScrapStats(id, createdAt, m, o);
    }

    @Test
    @DisplayName("S1 손 계산: 초과 분자가 0 이하이거나 담은 취향 메이트가 1명인 프로그램은 빠진다")
    void handCalculation() {
        List<ProgramScrapStats> input = List.of(
                stats(id(2), at(11, 1), 3, 6),
                stats(id(3), at(11, 2), 2, 2),
                stats(id(7), at(11, 3), 2, 3),
                stats(id(4), at(11, 4), 1, 4));

        List<UUID> result = VibeMateScorer.rank(input, 3, 6);

        assertThat(result).containsExactly(id(3), id(7));
    }

    @Test
    @DisplayName("S2 담은 취향 메이트 수가 초과 비율보다 먼저다")
    void vibemateCountBeforeExcess() {
        ProgramScrapStats x = stats(id(1), at(11, 1), 3, 8);
        ProgramScrapStats y = stats(id(2), at(11, 2), 2, 2);

        List<UUID> result = VibeMateScorer.rank(List.of(y, x), 3, 10);

        assertThat(result).containsExactly(id(1), id(2));
    }

    @Test
    @DisplayName("S3 초과 분자가 0이면 제외한다")
    void zeroExcessExcluded() {
        List<UUID> result = VibeMateScorer.rank(List.of(stats(id(1), at(11, 1), 2, 4)), 3, 6);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("S4 담은 취향 메이트가 1명이면 초과가 커도 제외한다")
    void singleVibemateExcluded() {
        List<UUID> result = VibeMateScorer.rank(List.of(stats(id(1), at(11, 1), 1, 1)), 3, 10);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("S5 값이 같으면 최근 등록순이다")
    void tieBreakByCreatedAtDesc() {
        ProgramScrapStats a = stats(id(1), at(11, 2), 2, 2);
        ProgramScrapStats b = stats(id(2), at(11, 3), 2, 2);

        List<UUID> result = VibeMateScorer.rank(List.of(a, b), 3, 6);

        assertThat(result).containsExactly(id(2), id(1));
    }

    @Test
    @DisplayName("S6 값과 등록 시각이 같으면 id 문자열 내림차순이다")
    void tieBreakByIdDesc() {
        LocalDateTime same = at(11, 2);
        ProgramScrapStats low = stats(id(1), same, 2, 2);
        ProgramScrapStats high = stats(id(2), same, 2, 2);

        List<UUID> result = VibeMateScorer.rank(List.of(low, high), 3, 6);

        assertThat(result).containsExactly(id(2), id(1));
    }

    @Test
    @DisplayName("S7 빈 입력은 빈 결과다")
    void emptyInput() {
        assertThat(VibeMateScorer.rank(List.of(), 3, 6)).isEmpty();
    }

    @Test
    @DisplayName("S8 등록 시각이 null이면 가장 뒤로 보낸다")
    void nullCreatedAtLast() {
        ProgramScrapStats a = stats(id(1), null, 2, 2);
        ProgramScrapStats b = stats(id(2), at(11, 1), 2, 2);

        List<UUID> result = VibeMateScorer.rank(List.of(a, b), 3, 6);

        assertThat(result).containsExactly(id(2), id(1));
    }
}
