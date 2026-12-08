
package com.digniche.muntum.editorpick.dto.response;

import com.digniche.muntum.editorpick.entity.EditorPick;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 공개 에디터픽 상세 응답
 *
 * 에디터픽 본문과 공개 가능한 연결 프로그램 반환
 */
public record EditorPickDetailResponse(

        UUID id,
        String title,
        String description,
        String imageUrl,
        LocalDateTime createdAt,
        List<ProgramCardResponse> programs

) {

    public static EditorPickDetailResponse from(
            EditorPick editorPick,
            List<ProgramCardResponse> programs
    ) {
        return new EditorPickDetailResponse(
                editorPick.getId(),
                editorPick.getTitle(),
                editorPick.getDescription(),
                editorPick.getImageUrl(),
                editorPick.getCreatedAt(),
                programs
        );
    }
}
