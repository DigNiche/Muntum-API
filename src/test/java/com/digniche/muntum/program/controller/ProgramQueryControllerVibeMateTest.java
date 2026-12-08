package com.digniche.muntum.program.controller;

import com.digniche.muntum.global.security.UserPrincipal;
import com.digniche.muntum.global.security.jwt.JwtAuthenticationFilter;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.dto.response.VibeMateProgramPageResponse;
import com.digniche.muntum.program.service.ProgramQueryService;
import com.digniche.muntum.program.service.VibeMateProgramService;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommendationEmptyReason;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 취향이 비슷한 유저 스크랩 API의 요청 검증과 응답 형식.
 * 필터를 끄고 확인하므로 인증 규칙(비로그인 401)은 여기서 검증하지 않는다.
 */
@WebMvcTest(ProgramQueryController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class ProgramQueryControllerVibeMateTest {

    private static final String PATH = "/api/v1/programs/me/vibe-mate-recommend";
    private static final UUID USER_ID = UUID.randomUUID();

    @Autowired MockMvc mockMvc;

    @MockitoBean ProgramQueryService programQueryService;
    @MockitoBean VibeMateProgramService vibeMateProgramService;
    @MockitoBean JwtAuthenticationFilter jwtAuthenticationFilter; // 슬라이스가 Filter Bean을 끌어온다

    @BeforeEach
    void login() {
        UserPrincipal principal = new UserPrincipal(USER_ID, "AUDIENCE");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private static VibeMateProgramPageResponse response(List<ProgramCardResponse> content,
                                                        VibeMateRecommendationEmptyReason reason) {
        return new VibeMateProgramPageResponse(content, 0, 10, content.size(), content.isEmpty() ? 0 : 1,
                true, true, false, false, reason);
    }

    @Test
    @DisplayName("W-1 파라미터를 생략하면 page 0, size 10이고 빈 사유를 내린다")
    void w1() throws Exception {
        when(vibeMateProgramService.getSimilarUsersScrapPrograms(USER_ID, 0, 10))
                .thenReturn(response(List.of(), VibeMateRecommendationEmptyReason.NOT_ENOUGH_VIBEMATE));

        mockMvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("취향이 비슷한 유저 스크랩 프로그램 목록 조회에 성공했습니다."))
                .andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.emptyReason").value("NOT_ENOUGH_VIBEMATE"))
                .andExpect(jsonPath("$.status").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());

        verify(vibeMateProgramService).getSimilarUsersScrapPrograms(USER_ID, 0, 10);
    }

    @ParameterizedTest
    @CsvSource({
            "size, 0, 0, 10",
            "size, -1, 0, 10",
            "size, abc, 0, 10",
            "size, 100000, 0, 2000",
            "page, -1, 0, 10"
    })
    @DisplayName("W-2 범위를 벗어난 page·size는 오류 없이 기본값·Spring 상한(2000)으로 바꾼다")
    void w2(String name, String value, int page, int size) throws Exception {
        when(vibeMateProgramService.getSimilarUsersScrapPrograms(USER_ID, page, size))
                .thenReturn(response(List.of(), VibeMateRecommendationEmptyReason.NO_CANDIDATES));

        mockMvc.perform(get(PATH).param(name, value)).andExpect(status().isOk());

        verify(vibeMateProgramService).getSimilarUsersScrapPrograms(USER_ID, page, size);
    }

    @Test
    @DisplayName("W-3 sort를 보내도 무시한다")
    void w3() throws Exception {
        when(vibeMateProgramService.getSimilarUsersScrapPrograms(USER_ID, 0, 10))
                .thenReturn(response(List.of(), VibeMateRecommendationEmptyReason.NO_CANDIDATES));

        mockMvc.perform(get(PATH).param("sort", "title,desc")).andExpect(status().isOk());

        verify(vibeMateProgramService).getSimilarUsersScrapPrograms(USER_ID, 0, 10);
    }

    @Test
    @DisplayName("W-4 결과가 있으면 emptyReason 키는 있고 값은 null")
    void w4() throws Exception {
        UUID programId = UUID.randomUUID();
        ProgramCardResponse card = new ProgramCardResponse(programId, null, null, null, null, false, null, null, null,
                null, null, null, null, null, null, List.of(), false, false);
        when(vibeMateProgramService.getSimilarUsersScrapPrograms(USER_ID, 1, 5))
                .thenReturn(response(List.of(card), null));

        mockMvc.perform(get(PATH).param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(programId.toString()))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data", hasKey("emptyReason")))
                .andExpect(jsonPath("$.data.emptyReason").value(nullValue()))
                .andExpect(jsonPath("$.data", hasKey("hasPrevious")))
                .andExpect(jsonPath("$.data", hasKey("hasNext")));
    }
}
