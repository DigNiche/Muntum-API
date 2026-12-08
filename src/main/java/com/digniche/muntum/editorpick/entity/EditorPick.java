
package com.digniche.muntum.editorpick.entity;

import com.digniche.muntum.common.entity.BaseEntity;
import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "editor_picks",
        indexes = {
                @Index(
                        name = "idx_editor_picks_deleted_created",
                        columnList = "deleted_at, created_at, id"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EditorPick extends BaseEntity {

    public static final int MAX_TITLE_LENGTH = 100;
    public static final int MAX_DESCRIPTION_LENGTH = 5000;
    public static final int MAX_IMAGE_URL_LENGTH = 500;

    public static final int MIN_PROGRAM_COUNT = 1;
    public static final int MAX_PROGRAM_COUNT = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(
            name = "id",
            columnDefinition = "BINARY(16)",
            nullable = false,
            updatable = false
    )
    private UUID id;

    @Column(
            name = "title",
            nullable = false,
            length = MAX_TITLE_LENGTH
    )
    private String title;

    @Column(
            name = "description",
            columnDefinition = "TEXT",
            nullable = false
    )
    private String description;

    @Column(
            name = "image_url",
            nullable = false,
            length = MAX_IMAGE_URL_LENGTH
    )
    private String imageUrl;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(
            name = "deleted_by",
            columnDefinition = "BINARY(16)"
    )
    private UUID deletedBy;

    @Builder
    public EditorPick(
            String title,
            String description,
            String imageUrl
    ) {
        validateContent(title, description, imageUrl);

        this.title = title;
        this.description = description;
        this.imageUrl = imageUrl;
    }

    /**
     * 에디터픽 기본 정보 및 대표 이미지 변경
     */
    public void update(
            String title,
            String description,
            String imageUrl
    ) {
        validateContent(title, description, imageUrl);

        this.title = title;
        this.description = description;
        this.imageUrl = imageUrl;
    }

    /**
     * 논리 삭제
     */
    public void softDelete(UUID deletedBy) {
        if (deletedBy == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }

        this.deletedAt = LocalDateTime.now();
        this.deletedBy = deletedBy;
    }

    /**
     * 콘텐츠의 기본 유효성 검증
     */
    private static void validateContent(
            String title,
            String description,
            String imageUrl
    ) {
        if (title == null
                || title.isBlank()
                || title.length() > MAX_TITLE_LENGTH) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }

        if (description == null
                || description.isBlank()
                || description.length()
                > MAX_DESCRIPTION_LENGTH) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }

        if (imageUrl == null
                || imageUrl.isBlank()
                || imageUrl.length()
                > MAX_IMAGE_URL_LENGTH) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }
    }
}
