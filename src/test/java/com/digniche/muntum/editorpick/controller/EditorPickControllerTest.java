package com.digniche.muntum.editorpick.controller;

import com.digniche.muntum.auth.service.AccessTokenService;
import com.digniche.muntum.editorpick.dto.request.EditorPickRequest;
import com.digniche.muntum.editorpick.dto.response.*;
import com.digniche.muntum.editorpick.service.EditorPickService;
import com.digniche.muntum.global.PageResponse;
import com.digniche.muntum.global.config.SecurityConfig;
import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import com.digniche.muntum.global.security.jwt.JwtAuthenticationFilter;
import com.digniche.muntum.global.security.jwt.JwtProvider;
import com.digniche.muntum.global.security.jwt.exception.JwtAccessDeniedHandler;
import com.digniche.muntum.global.security.jwt.exception.JwtAuthenticationEntryPoint;
import com.digniche.muntum.user.entity.UserStatus;
import com.digniche.muntum.user.repository.UserRepository;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {EditorPickController.class, ManagerEditorPickController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, JwtAccessDeniedHandler.class})
@ActiveProfiles("editorpick-test")
class EditorPickControllerTest {
    private static final String PUBLIC = "/api/v1/editor-picks";
    private static final String MANAGER = "/api/v1/manager/editor-picks";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PICK_ID = UUID.randomUUID();
    private static final UUID PROGRAM_ID = UUID.randomUUID();
    private static final String URL = "https://example.test/cover.png";
    @Autowired MockMvc mvc;
    @MockitoBean EditorPickService service;
    @MockitoBean JwtProvider jwtProvider;
    @MockitoBean AccessTokenService accessTokenService;
    @MockitoBean UserRepository userRepository;

    @Test
    void anonymousCanReadPublicList() throws Exception {
        when(service.getPublicList(0, 5)).thenReturn(PageResponse.from(Page.<EditorPickSummaryResponse>empty()));
        mvc.perform(get(PUBLIC).param("size", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    void anonymousCanReadPublicDetail() throws Exception {
        when(service.getPublicDetail(PICK_ID)).thenReturn(new EditorPickDetailResponse(
                PICK_ID, "제목", "설명", URL, LocalDateTime.now(), List.of()));
        mvc.perform(get(PUBLIC + "/{id}", PICK_ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(PICK_ID.toString()))
                .andExpect(jsonPath("$.data.programs").isEmpty());
    }

    @Test
    void anonymousCannotReadManagerList() throws Exception {
        mvc.perform(get(MANAGER)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").value("A008"));
        verifyNoInteractions(service);
    }

    @Test
    void audienceCannotReadManagerList() throws Exception {
        mvc.perform(get(MANAGER).header("Authorization", token("AUDIENCE")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("A005"));
        verifyNoInteractions(service);
    }

    @Test
    void curatorCannotDelete() throws Exception {
        mvc.perform(delete(MANAGER + "/{id}", PICK_ID).header("Authorization", token("CURATOR")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("A005"));
        verifyNoInteractions(service);
    }

    @Test
    void managerCanReadManagerList() throws Exception {
        when(service.getManagerList(null, 0, 20)).thenReturn(PageResponse.from(Page.<ManagerEditorPickSummaryResponse>empty()));
        mvc.perform(get(MANAGER).header("Authorization", token("MANAGER")))
                .andExpect(status().isOk());
    }

    @Test
    void managerCanCreateWithOneImage() throws Exception {
        when(service.create(any(EditorPickRequest.class), any(MultipartFile.class))).thenReturn(detail());
        mvc.perform(multipart(MANAGER).file(json("제목")).file(image())
                        .header("Authorization", token("MANAGER")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.id").value(PICK_ID.toString()));
        verify(service).create(any(EditorPickRequest.class), any(MultipartFile.class));
    }

    @Test
    void multipleImagePartsAreRejected() throws Exception {
        mvc.perform(multipart(MANAGER).file(json("제목")).file(image()).file(image())
                        .header("Authorization", token("MANAGER")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("007"));
        verifyNoInteractions(service);
    }

    @Test
    void missingImageDelegatesToServiceAndReturnsEP004() throws Exception {
        when(service.create(any(EditorPickRequest.class), isNull())).thenThrow(new BusinessException(ErrorCode.EDITOR_PICK_IMAGE_REQUIRED));
        mvc.perform(multipart(MANAGER).file(json("제목")).header("Authorization", token("MANAGER")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("EP004"));
    }

    @Test
    void blankTitleIsRejectedByRequestValidation() throws Exception {
        mvc.perform(multipart(MANAGER).file(json(" ")).file(image()).header("Authorization", token("MANAGER")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("007"));
        verifyNoInteractions(service);
    }

    @Test
    void managerCanUpdateWithoutImageAndUsesAuthenticatedId() throws Exception {
        when(service.update(eq(PICK_ID), any(EditorPickRequest.class), isNull(), eq(USER_ID))).thenReturn(detail());
        mvc.perform(multipart(HttpMethod.PUT, MANAGER + "/{id}", PICK_ID).file(json("제목"))
                        .header("Authorization", token("MANAGER")))
                .andExpect(status().isOk());
        verify(service).update(eq(PICK_ID), any(EditorPickRequest.class), isNull(), eq(USER_ID));
    }

    @Test
    void managerCanDeleteAndUsesAuthenticatedId() throws Exception {
        mvc.perform(delete(MANAGER + "/{id}", PICK_ID).header("Authorization", token("MANAGER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").doesNotExist());
        verify(service).delete(PICK_ID, USER_ID);
    }

    @Test
    void invalidPageSizeIsRejected() throws Exception {
        mvc.perform(get(PUBLIC).param("size", "101"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("007"));
        verifyNoInteractions(service);
    }

    @Test
    void invalidUuidIsRejected() throws Exception {
        mvc.perform(get(PUBLIC + "/not-a-uuid"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("007"));
        verifyNoInteractions(service);
    }

    @Test
    void missingPickIs404() throws Exception {
        when(service.getPublicDetail(PICK_ID)).thenThrow(new BusinessException(ErrorCode.EDITOR_PICK_NOT_FOUND));
        mvc.perform(get(PUBLIC + "/{id}", PICK_ID))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("EP001"));
    }

    @Test
    void expiredTokenIsRejectedEvenOnPublicEndpoint() throws Exception {
        when(jwtProvider.validAccessToken("expired")).thenThrow(new BusinessException(ErrorCode.EXPIRED_TOKEN));
        mvc.perform(get(PUBLIC).header("Authorization", "Bearer expired"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").value("A007"));
        verifyNoInteractions(service);
    }

    @Test
    void publicPathDoesNotPermitAnonymousWrite() throws Exception {
        mvc.perform(post(PUBLIC)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    private String token(String role) {
        String token = "test-" + role;
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn(USER_ID.toString());
        when(claims.get("role", String.class)).thenReturn(role);
        when(jwtProvider.validAccessToken(token)).thenReturn(claims);
        when(userRepository.existsByIdAndStatus(USER_ID, UserStatus.ACTIVE)).thenReturn(true);
        return "Bearer " + token;
    }

    private MockMultipartFile json(String title) {
        String json = "{\"title\":\"" + title + "\",\"description\":\"설명\",\"programIds\":[\"" + PROGRAM_ID + "\"]}";
        return new MockMultipartFile("editorPick", "", "application/json", json.getBytes(StandardCharsets.UTF_8));
    }

    private MockMultipartFile image() {
        // Service가 mock이므로 이 테스트는 이미지 내용 검증이 아닌 HTTP 바인딩만 검사한다.
        return new MockMultipartFile("image", "test.png", "image/png", new byte[]{1});
    }

    private ManagerEditorPickDetailResponse detail() {
        return new ManagerEditorPickDetailResponse(PICK_ID, "제목", "설명", URL, LocalDateTime.now(), LocalDateTime.now(), List.of());
    }
}
