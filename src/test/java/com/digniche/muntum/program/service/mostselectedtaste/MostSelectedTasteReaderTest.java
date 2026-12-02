package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.repository.TasteKeywordProgram;
import com.digniche.muntum.program.repository.TasteKeywordSelectionCount;
import com.digniche.muntum.program.repository.ProgramQueryRepository;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MostSelectedTasteReaderTest {

    @Mock private ProgramQueryRepository programQueryRepository;

    @InjectMocks private MostSelectedTasteReader reader;

    @Test
    void 순위_순서를_지키고_후보가_없는_키워드는_빼며_중복_후보는_한_번만_담는다() {
        UUID first = UUID.randomUUID();
        UUID noCandidate = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        when(programQueryRepository.findKeywordSelectionRanking()).thenReturn(List.of(
                new TasteKeywordSelectionCount(first, "1위", 3),
                new TasteKeywordSelectionCount(noCandidate, "후보 없음", 2),
                new TasteKeywordSelectionCount(third, "3위", 1)));
        when(programQueryRepository.findMostSelectedTasteCandidates(
                List.of(first, noCandidate, third), ProgramStatus.ACTIVE)).thenReturn(List.of(
                new TasteKeywordProgram(third, p2),
                new TasteKeywordProgram(first, p1),
                new TasteKeywordProgram(first, p1)));

        MostSelectedTasteSnapshot snapshot = reader.calculateSnapshot();

        assertThat(snapshot.createdAt()).isNotNull();
        assertThat(snapshot.keywords()).containsExactly(
                new RankedKeyword(first, "1위", 3, List.of(p1)),
                new RankedKeyword(third, "3위", 1, List.of(p2)));
    }

    @Test
    void 순위가_비어_있으면_후보를_조회하지_않고_빈_스냅샷을_만든다() {
        when(programQueryRepository.findKeywordSelectionRanking()).thenReturn(List.of());

        MostSelectedTasteSnapshot snapshot = reader.calculateSnapshot();

        assertThat(snapshot.isEmpty()).isTrue();
        verifyNoMoreInteractions(programQueryRepository);
    }

    @Test
    void 재확인할_id가_없으면_DB를_조회하지_않는다() {
        assertThat(reader.findAlivePrograms(List.of())).isEmpty();
        verifyNoInteractions(programQueryRepository);
    }

    @Test
    void 살아_있는_프로그램을_id로_찾을_수_있게_돌려준다() {
        UUID alive = UUID.randomUUID();
        UUID dead = UUID.randomUUID();
        Program program = mock(Program.class);
        when(program.getId()).thenReturn(alive);
        when(programQueryRepository.findAliveByIds(List.of(alive, dead), ProgramStatus.ACTIVE))
                .thenReturn(List.of(program));

        Map<UUID, Program> result = reader.findAlivePrograms(List.of(alive, dead));

        assertThat(result).containsExactly(Map.entry(alive, program));
    }
}
