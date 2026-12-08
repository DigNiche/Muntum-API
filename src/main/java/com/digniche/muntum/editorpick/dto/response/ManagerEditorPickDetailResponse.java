
package com.digniche.muntum.editorpick.dto.response;

import com.digniche.muntum.editorpick.entity.EditorPick;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 관리자 에디터픽 상세 응답
 */
public record ManagerEditorPickDetailResponse(

        UUID id,
        String title,
        String description,
        String imageUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<ProgramCardResponse> programs

) {

    public static ManagerEditorPickDetailResponse from(
            EditorPick editorPick,
            List<ProgramCardResponse> programs
    ) {
        return new ManagerEditorPickDetailResponse(
                editorPick.getId(),
                editorPick.getTitle(),
                editorPick.getDescription(),
                editorPick.getImageUrl(),
                editorPick.getCreatedAt(),
                editorPick.getUpdatedAt(),
                programs
        );
    }
}
