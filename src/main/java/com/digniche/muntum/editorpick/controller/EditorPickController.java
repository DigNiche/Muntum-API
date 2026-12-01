
package com.digniche.muntum.editorpick.controller;

import com.digniche.muntum.editorpick.dto.response.EditorPickDetailResponse;
import com.digniche.muntum.editorpick.dto.response.EditorPickSummaryResponse;
import com.digniche.muntum.editorpick.service.EditorPickService;
import com.digniche.muntum.global.ApiResponse;
import com.digniche.muntum.global.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 일반 사용자 에디터픽 공개 조회 API
 *
 * 비로그인 사용자도 접근 가능
 */
@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/api/v1/editor-picks")
public class EditorPickController {

    private final EditorPickService editorPickService;

    /**
     * 공개 에디터픽 목록 조회
     *
     * 피드 캐러셀 및 에디터픽 전체보기
     */
    @GetMapping
    public ResponseEntity<
            ApiResponse<
                    PageResponse<EditorPickSummaryResponse>
                    >>
    getEditorPicks(

            @RequestParam(defaultValue = "0")
            @Min(
                    value = 0,
                    message = "페이지 번호는 0 이상이어야 합니다."
            )
            int page,

            @RequestParam(defaultValue = "20")
            @Min(
                    value = 1,
                    message = "페이지 크기는 1 이상이어야 합니다."
            )
            @Max(
                    value = 100,
                    message = "페이지 크기는 100 이하여야 합니다."
            )
            int size

    ) {
        PageResponse<EditorPickSummaryResponse> response =
                editorPickService.getPublicList(
                        page,
                        size
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "에디터픽 목록 조회에 성공했습니다.",
                        response
                )
        );
    }

    /**
     * 공개 에디터픽 상세 조회
     */
    @GetMapping("/{editor_pick_id}")
    public ResponseEntity<
            ApiResponse<EditorPickDetailResponse>>
    getEditorPick(

            @PathVariable("editor_pick_id")
            UUID editorPickId

    ) {
        EditorPickDetailResponse response =
                editorPickService.getPublicDetail(
                        editorPickId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "에디터픽 상세 조회에 성공했습니다.",
                        response
                )
        );
    }
}
