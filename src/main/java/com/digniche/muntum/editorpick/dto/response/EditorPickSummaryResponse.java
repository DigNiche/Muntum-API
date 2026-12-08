
package com.digniche.muntum.editorpick.dto.response;

import com.digniche.muntum.editorpick.entity.EditorPick;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 공개 에디터픽 목록 응답
 *
 * 피드 상단 캐러셀과 에디터픽 전체보기에서 사용
 */
public record EditorPickSummaryResponse(

        UUID id,
        String title,
        String imageUrl,
        LocalDateTime createdAt

) {

    public static EditorPickSummaryResponse from(
            EditorPick editorPick
    ) {
        return new EditorPickSummaryResponse(
                editorPick.getId(),
                editorPick.getTitle(),
                editorPick.getImageUrl(),
                editorPick.getCreatedAt()
        );
    }
}
