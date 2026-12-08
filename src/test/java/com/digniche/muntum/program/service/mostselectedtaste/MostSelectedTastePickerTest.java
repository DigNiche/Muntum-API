package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTastePicker.Pick;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class MostSelectedTastePickerTest {

    private final MostSelectedTastePicker picker = new MostSelectedTastePicker();

    private static RankedKeyword keyword(String name, UUID... programIds) {
        return new RankedKeyword(UUID.randomUUID(), name, 1, List.of(programIds));
    }

    private static UUID id() {
        return UUID.randomUUID();
    }

    private List<Pick> pick(List<RankedKeyword> ranked, int size) {
        return picker.pick(ranked, size, Map.of(), Set.of(), new Random(1));
    }

    @Test
    void 순위_순서대로_키워드마다_프로그램_하나씩_size개를_뽑는다() {
        UUID p1 = id(), p2 = id(), p3 = id();
        RankedKeyword a = keyword("조용한", p1);
        RankedKeyword b = keyword("감성적인", p2);
        RankedKeyword c = keyword("활동적인", p3);

        List<Pick> picks = pick(List.of(a, b, c), 2);

        assertThat(picks).containsExactly(
                new Pick(a.id(), "조용한", p1),
                new Pick(b.id(), "감성적인", p2));
    }

    @Test
    void 이미_뽑힌_프로그램은_다시_뽑지_않고_후보가_없으면_건너뛴다() {
        UUID shared = id();
        UUID other = id();
        RankedKeyword a = keyword("a", shared);
        RankedKeyword b = keyword("b", shared);
        RankedKeyword c = keyword("c", other);

        List<Pick> picks = pick(List.of(a, b, c), 3);

        assertThat(picks).extracting(Pick::keywordId).containsExactly(a.id(), c.id());
        assertThat(picks).extracting(Pick::programId).containsExactly(shared, other);
    }

    @Test
    void 후보가_모자라면_있는_만큼만_뽑는다() {
        RankedKeyword a = keyword("a", id());

        assertThat(pick(List.of(a), 15)).hasSize(1);
    }

    @Test
    void 순위가_비어_있으면_빈_목록이다() {
        assertThat(pick(List.of(), 15)).isEmpty();
    }

    @Test
    void 상한이_없으므로_아주_큰_size도_처리한다() {
        RankedKeyword a = keyword("a", id());

        assertThat(pick(List.of(a), Integer.MAX_VALUE)).hasSize(1);
    }

    @Test
    void 죽은_프로그램은_어느_키워드에서도_뽑지_않는다() {
        UUID dead = id();
        UUID alive = id();
        RankedKeyword a = keyword("a", dead);
        RankedKeyword b = keyword("b", dead, alive);

        List<Pick> picks = picker.pick(List.of(a, b), 2, Map.of(), Set.of(dead), new Random(1));

        assertThat(picks).containsExactly(new Pick(b.id(), "b", alive));
    }

    @Test
    void 다시_뽑을_때_살아_있는_카드는_제자리에_두고_빈자리만_채운다() {
        UUID pa = id(), pb = id(), dead = id(), replacement = id(), pd = id(), pe = id();
        RankedKeyword a = keyword("a", pa, id(), id());
        RankedKeyword b = keyword("b", pb, id());
        RankedKeyword c = keyword("c", dead, replacement);
        RankedKeyword d = keyword("d", pd, id());
        RankedKeyword e = keyword("e", pe, id());
        Map<UUID, UUID> preferred = Map.of(a.id(), pa, b.id(), pb, d.id(), pd, e.id(), pe);

        List<Pick> picks = picker.pick(List.of(a, b, c, d, e), 5, preferred, Set.of(dead), new Random(1));

        assertThat(picks).extracting(Pick::keywordId)
                .containsExactly(a.id(), b.id(), c.id(), d.id(), e.id());
        assertThat(picks).extracting(Pick::programId)
                .containsExactly(pa, pb, replacement, pd, pe);
    }

    @Test
    void 살아_있는_카드의_프로그램은_다른_키워드가_뽑지_못한다() {
        UUID kept = id();
        RankedKeyword a = keyword("a", kept);
        RankedKeyword b = keyword("b", kept);

        List<Pick> picks = picker.pick(List.of(a, b), 2, Map.of(b.id(), kept), Set.of(), new Random(1));

        assertThat(picks).containsExactly(new Pick(b.id(), "b", kept));
    }

    @Test
    void 새로_뽑는_카드는_살아_있는_카드의_자리를_빼앗지_않는다() {
        UUID pa = id(), pb = id(), kept = id();
        RankedKeyword a = keyword("a", pa);
        RankedKeyword b = keyword("b", pb);
        RankedKeyword c = keyword("c", kept);

        List<Pick> picks = picker.pick(List.of(a, b, c), 2, Map.of(c.id(), kept), Set.of(), new Random(1));

        assertThat(picks).extracting(Pick::programId).containsExactly(pa, kept);
    }

    @Test
    void 같은_seed는_같은_결과이고_seed가_다르면_결과가_달라진다() {
        UUID[] candidates = IntStream.range(0, 5).mapToObj(i -> id()).toArray(UUID[]::new);
        List<RankedKeyword> ranked = List.of(keyword("a", candidates));

        Set<UUID> seen = new HashSet<>();
        for (int seed = 0; seed < 100; seed++) {
            seen.add(picker.pick(ranked, 1, Map.of(), Set.of(), new Random(seed)).get(0).programId());
        }

        assertThat(seen).hasSizeGreaterThan(1);
        assertThat(picker.pick(ranked, 1, Map.of(), Set.of(), new Random(7)))
                .isEqualTo(picker.pick(ranked, 1, Map.of(), Set.of(), new Random(7)));
    }

    @Test
    void 입력은_바꾸지_않는다() {
        UUID kept = id(), dead = id();
        RankedKeyword a = keyword("a", kept);
        RankedKeyword b = keyword("b", dead, id());
        List<RankedKeyword> ranked = new ArrayList<>(List.of(a, b));
        Map<UUID, UUID> preferred = Map.of(a.id(), kept);   // 불변: 바꾸려 하면 예외
        Set<UUID> deadIds = Set.of(dead);

        picker.pick(ranked, 2, preferred, deadIds, new Random(1));

        assertThat(ranked).containsExactly(a, b);
    }
}
