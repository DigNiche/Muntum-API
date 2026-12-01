
package com.digniche.muntum.editorpick.dto.response;

import com.digniche.muntum.editorpick.entity.EditorPick;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 관리자 에디터픽 목록 응답
 */
public record ManagerEditorPickSummaryResponse(

        UUID id,
        String title,
        String imageUrl,
        long programCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt

) {

    public static ManagerEditorPickSummaryResponse from(
            EditorPick editorPick,
            long programCount
    ) {
        return new ManagerEditorPickSummaryResponse(
                editorPick.getId(),
                editorPick.getTitle(),
                editorPick.getImageUrl(),
                programCount,
                editorPick.getCreatedAt(),
                editorPick.getUpdatedAt()
        );
    }
}
