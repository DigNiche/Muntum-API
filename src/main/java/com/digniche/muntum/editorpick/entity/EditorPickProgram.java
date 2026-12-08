
package com.digniche.muntum.editorpick.entity;

import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import com.digniche.muntum.program.entity.Program;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * 에디터픽과 프로그램의 연결 엔티티
 */
@Entity
@Table(
        name = "editor_pick_programs",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_editor_pick_programs_pick_program",
                        columnNames = {
                                "editor_pick_id",
                                "program_id"
                        }
                ),
                @UniqueConstraint(
                        name = "uk_editor_pick_programs_pick_order",
                        columnNames = {
                                "editor_pick_id",
                                "display_order"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_editor_pick_programs_program_id",
                        columnList = "program_id"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EditorPickProgram {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(
            name = "id",
            columnDefinition = "BINARY(16)",
            nullable = false,
            updatable = false
    )
    private UUID id;

    @ManyToOne(
            fetch = FetchType.LAZY,
            optional = false
    )
    @JoinColumn(
            name = "editor_pick_id",
            nullable = false,
            foreignKey = @ForeignKey(
                    name = "fk_editor_pick_programs_pick"
            )
    )
    private EditorPick editorPick;

    @ManyToOne(
            fetch = FetchType.LAZY,
            optional = false
    )
    @JoinColumn(
            name = "program_id",
            nullable = false,
            foreignKey = @ForeignKey(
                    name = "fk_editor_pick_programs_program"
            )
    )
    private Program program;

    @Column(
            name = "display_order",
            nullable = false
    )
    private int displayOrder;

    @Builder
    public EditorPickProgram(
            EditorPick editorPick,
            Program program,
            int displayOrder
    ) {
        if (editorPick == null || program == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }

        if (displayOrder < 1
                || displayOrder > EditorPick.MAX_PROGRAM_COUNT) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }

        this.editorPick = editorPick;
        this.program = program;
        this.displayOrder = displayOrder;
    }
}
