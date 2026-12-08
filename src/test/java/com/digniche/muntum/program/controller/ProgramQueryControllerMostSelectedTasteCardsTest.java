package com.digniche.muntum.program.controller;

import com.digniche.muntum.global.security.jwt.JwtAuthenticationFilter;
import com.digniche.muntum.program.dto.response.FeaturedKeywordResponse;
import com.digniche.muntum.program.dto.response.MostSelectedTasteCardResponse;
import com.digniche.muntum.program.dto.response.TasteKeywordProgramCardResponse;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.program.service.ProgramQueryService;
import com.digniche.muntum.program.service.VibeMateProgramService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 취향 키워드 랜덤 카드 API의 요청 검증과 응답 형식.
 * 필터를 끄고 확인하므로 인증 규칙(비로그인 허용, 만료 토큰 401)은 여기서 검증하지 않는다.
 */
@WebMvcTest(ProgramQueryController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class ProgramQueryControllerMostSelectedTasteCardsTest {

    private static final String PATH = "/api/v1/programs/most-selected-tastes-random";

    @Autowired MockMvc mockMvc;

    @MockitoBean ProgramQueryService programQueryService;
    @MockitoBean VibeMateProgramService vibeMateProgramService;
    @MockitoBean JwtAuthenticationFilter jwtAuthenticationFilter; // 슬라이스가 Filter Bean을 끌어온다

    @Test
    void size를_생략하면_15다() throws Exception {
        when(programQueryService.getMostSelectedTasteCards(15)).thenReturn(List.of());

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.message").value("취향 키워드 카드 조회에 성공했습니다."))
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());

        verify(programQueryService).getMostSelectedTasteCards(15);
    }

    @Test
    void 큰_size도_그대로_넘긴다() throws Exception {
        when(programQueryService.getMostSelectedTasteCards(1000)).thenReturn(List.of());

        mockMvc.perform(get(PATH).param("size", "1000")).andExpect(status().isOk());

        verify(programQueryService).getMostSelectedTasteCards(1000);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void size가_1보다_작으면_400이다(String size) throws Exception {
        mockMvc.perform(get(PATH).param("size", size))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("007"))
                .andExpect(jsonPath("$.message").value("getMostSelectedTasteCards.size: size는 1 이상이어야 합니다"));

        verifyNoInteractions(programQueryService);
    }

    @Test
    void size가_숫자가_아니면_400이다() throws Exception {
        mockMvc.perform(get(PATH).param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("007"));

        verifyNoInteractions(programQueryService);
    }

    @Test
    void 카드는_program과_featuredKeyword를_담는다() throws Exception {
        UUID programId = UUID.randomUUID();
        UUID keywordId = UUID.randomUUID();
        TasteKeywordProgramCardResponse program = new TasteKeywordProgramCardResponse(programId, "겨울 전시", ProgramType.EXHIBITION,
                "", null, true, null, "장소", "주소", null, null, null, null,
                ProgramStatus.ACTIVE, null, false, true);
        when(programQueryService.getMostSelectedTasteCards(15)).thenReturn(List.of(
                new MostSelectedTasteCardResponse(program, new FeaturedKeywordResponse(keywordId, "조용한"))));

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].program.id").value(programId.toString()))
                .andExpect(jsonPath("$.data[0].program.isNew").value(true))
                .andExpect(jsonPath("$.data[0].program.ended").value(false))
                .andExpect(jsonPath("$.data[0].program.keywords").doesNotExist())
                .andExpect(jsonPath("$.data[0].featuredKeyword.id").value(keywordId.toString()))
                .andExpect(jsonPath("$.data[0].featuredKeyword.name").value("조용한"));
    }
}
