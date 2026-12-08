
package com.digniche.muntum.editorpick.repository;

import com.digniche.muntum.editorpick.entity.EditorPickProgram;
import com.digniche.muntum.program.entity.ProgramStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * 에디터픽 - 프로그램 연결 데이터 접근 계층
 */
public interface EditorPickProgramRepository
        extends JpaRepository<EditorPickProgram, UUID> {

    /**
     * 관리자 상세 조회용
     *
     * 숨김 및 삭제된 프로그램을 포함하여 기존 연결 데이터를 표시 순서대로 조회
     */
    @Query("""
        SELECT link
        FROM EditorPickProgram link
        JOIN FETCH link.program
        WHERE link.editorPick.id = :editorPickId
        ORDER BY link.displayOrder ASC
        """)
    List<EditorPickProgram> findAllByEditorPickId(
            @Param("editorPickId") UUID editorPickId
    );

    /**
     * 공개 상세 조회용
     *
     * 삭제되지 않은 에디터픽과 공개 가능한 프로그램만 반환
     */
    @Query("""
        SELECT link
        FROM EditorPickProgram link
        JOIN FETCH link.program p
        WHERE link.editorPick.id = :editorPickId
          AND link.editorPick.deletedAt IS NULL
          AND p.deletedAt IS NULL
          AND p.status IN :statuses
        ORDER BY link.displayOrder ASC
        """)
    List<EditorPickProgram> findPublicByEditorPickId(
            @Param("editorPickId") UUID editorPickId,
            @Param("statuses")
            Collection<ProgramStatus> statuses
    );

    /**
     * 관리자 목록용 프로그램 연결 개수 일괄 조회
     */
    @Query("""
        SELECT
            link.editorPick.id AS editorPickId,
            COUNT(link) AS programCount
        FROM EditorPickProgram link
        WHERE link.editorPick.id IN :editorPickIds
        GROUP BY link.editorPick.id
        """)
    List<ProgramCount> countByEditorPickIds(
            @Param("editorPickIds")
            Collection<UUID> editorPickIds
    );

    /**
     * 에디터픽 ID별 연결 개수 조회 결과
     */
    interface ProgramCount {

        UUID getEditorPickId();

        long getProgramCount();
    }

    /**
     * 연결 프로그램 전체 교체용
     *
     * Program 연결 행만 삭제
     * 상위 EditorPick의 영속 상태는 유지
     */
    @Modifying(flushAutomatically = true)
    @Query("""
        DELETE FROM EditorPickProgram link
        WHERE link.editorPick.id = :editorPickId
        """)
    int deleteAllByEditorPickId(
            @Param("editorPickId") UUID editorPickId
    );
}
