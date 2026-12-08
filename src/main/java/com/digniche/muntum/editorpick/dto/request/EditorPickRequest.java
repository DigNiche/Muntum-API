
package com.digniche.muntum.editorpick.dto.request;

import com.digniche.muntum.editorpick.entity.EditorPick;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * 에디터픽 등록 및 수정 요청
 */
public record EditorPickRequest(

        @NotBlank(message = "에디터픽 제목은 필수입니다.")
        @Size(
                max = EditorPick.MAX_TITLE_LENGTH,
                message = "에디터픽 제목은 최대 100자까지 입력할 수 있습니다."
        )
        String title,

        @NotBlank(message = "에디터픽 설명은 필수입니다.")
        @Size(
                max = EditorPick.MAX_DESCRIPTION_LENGTH,
                message = "에디터픽 설명은 최대 5000자까지 입력할 수 있습니다."
        )
        String description,

        @NotNull(message = "연결 프로그램은 필수입니다.")
        @Size(
                min = EditorPick.MIN_PROGRAM_COUNT,
                max = EditorPick.MAX_PROGRAM_COUNT,
                message = "프로그램은 최소 1개, 최대 5개까지 선택할 수 있습니다."
        )
        List<@NotNull(message = "프로그램 ID는 필수입니다.") UUID> programIds

) {
}
