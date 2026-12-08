
package com.digniche.muntum.editorpick.controller;

import com.digniche.muntum.editorpick.dto.request.EditorPickRequest;
import com.digniche.muntum.editorpick.dto.response.ManagerEditorPickDetailResponse;
import com.digniche.muntum.editorpick.dto.response.ManagerEditorPickSummaryResponse;
import com.digniche.muntum.editorpick.service.EditorPickService;
import com.digniche.muntum.global.ApiResponse;
import com.digniche.muntum.global.PageResponse;
import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import com.digniche.muntum.global.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;
import java.util.List;

/**
 * 관리자 에디터픽 관리 API
 */
@RestController
@Validated
@RequiredArgsConstructor
@PreAuthorize("hasRole('MANAGER')")
@RequestMapping("/api/v1/manager/editor-picks")
public class ManagerEditorPickController {

    private final EditorPickService editorPickService;


    /**
     * 관리자 에디터픽 등록
     */

    @PostMapping(
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<
            ApiResponse<ManagerEditorPickDetailResponse>>
    createEditorPick(

            @Valid
            @RequestPart("editorPick")
            EditorPickRequest request,

            @RequestPart(
                    value = "image",
                    required = false
            )
            List<MultipartFile> images

    ) {
        ManagerEditorPickDetailResponse response =
                editorPickService.create(
                        request,
                        singleImage(images)
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        ApiResponse.success(
                                "에디터픽이 등록되었습니다.",
                                response
                        )
                );
    }


    /**
     * 관리자 에디터픽 목록 및 제목 검색
     */
    @GetMapping
    public ResponseEntity<
            ApiResponse<
                    PageResponse<ManagerEditorPickSummaryResponse>
                    >>
    getEditorPicks(

            @RequestParam(required = false)
            String search,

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
        PageResponse<ManagerEditorPickSummaryResponse> response =
                editorPickService.getManagerList(search, page, size);

        return ResponseEntity.ok(
                ApiResponse.success("관리자 에디터픽 목록 조회에 성공했습니다.", response)
        );
    }

    /**
     * 관리자 에디터픽 상세 조회
     */
    @GetMapping("/{editor_pick_id}")
    public ResponseEntity<
            ApiResponse<ManagerEditorPickDetailResponse>>
    getEditorPick(

            @PathVariable("editor_pick_id")
            UUID editorPickId

    ) {
        ManagerEditorPickDetailResponse response =
                editorPickService.getManagerDetail(editorPickId);

        return ResponseEntity.ok(
                ApiResponse.success("관리자 에디터픽 상세 조회에 성공했습니다.", response)
        );
    }

    /**
     * 관리자 에디터픽 수정
     */

    @PutMapping(
            value = "/{editor_pick_id}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<
            ApiResponse<ManagerEditorPickDetailResponse>>
    updateEditorPick(

            @PathVariable("editor_pick_id")
            UUID editorPickId,

            @Valid
            @RequestPart("editorPick")
            EditorPickRequest request,

            @RequestPart(
                    value = "image",
                    required = false
            )
            List<MultipartFile> images,

            @AuthenticationPrincipal
            UserPrincipal userPrincipal

    ) {
        ManagerEditorPickDetailResponse response =
                editorPickService.update(
                        editorPickId,
                        request,
                        singleImage(images),
                        userPrincipal.getUserId()
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "에디터픽이 수정되었습니다.",
                        response
                )
        );
    }


    /**
     * 관리자 에디터픽 삭제
     */
    @DeleteMapping("/{editor_pick_id}")
    public ResponseEntity<ApiResponse<Void>> deleteEditorPick(
            @PathVariable("editor_pick_id") UUID editorPickId,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        editorPickService.delete(
                editorPickId,
                userPrincipal.getUserId()
        );

        return ResponseEntity.ok(
                ApiResponse.success("에디터픽이 삭제되었습니다.", null)
        );
    }

    /**
     * 대표 이미지 Part는 최대 1개만 허용
     */
    private MultipartFile singleImage(
            List<MultipartFile> images
    ) {
        if (images == null || images.isEmpty()) {
            return null;
        }

        if (images.size() != 1) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }

        return images.get(0);
    }
}
