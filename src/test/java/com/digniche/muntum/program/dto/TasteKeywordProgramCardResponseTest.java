package com.digniche.muntum.program.dto;

import com.digniche.muntum.program.dto.response.TasteKeywordProgramCardResponse;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramType;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TasteKeywordProgramCardResponseTest {

    @Test
    void 기존_카드에서_keywords만_뺀_필드이고_값이_같다() throws Exception {
        Program program = Program.builder()
                .title("겨울 전시")
                .programType(ProgramType.EXHIBITION)
                .description("소개")
                .free(false)
                .price("1000원")
                .venueName("장소")
                .address("주소")
                .latitude(new BigDecimal("37.5"))
                .longitude(new BigDecimal("127.0"))
                .startDate(LocalDate.of(2000, 1, 1))
                .endDate(LocalDate.of(2000, 1, 2))
                .build();
        ReflectionTestUtils.setField(program, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(program, "createdAt", LocalDateTime.now().minusDays(1));

        TasteKeywordProgramCardResponse basic = TasteKeywordProgramCardResponse.from(program, "thumb");
        ProgramCardResponse card = ProgramCardResponse.from(program, "thumb", List.of());

        List<String> expected = Arrays.stream(ProgramCardResponse.class.getRecordComponents())
                .map(RecordComponent::getName)
                .filter(name -> !name.equals("keywords"))
                .toList();
        assertThat(TasteKeywordProgramCardResponse.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .containsExactlyElementsOf(expected);
        for (RecordComponent component : TasteKeywordProgramCardResponse.class.getRecordComponents()) {
            Object actual = component.getAccessor().invoke(basic);
            Object original = ProgramCardResponse.class.getMethod(component.getName()).invoke(card);
            assertThat(actual).as(component.getName()).isEqualTo(original);
        }
        assertThat(basic.ended()).isTrue();
        assertThat(basic.isNew()).isTrue();
    }
}
