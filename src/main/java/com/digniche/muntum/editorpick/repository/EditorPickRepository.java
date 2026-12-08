
package com.digniche.muntum.editorpick.repository;

import com.digniche.muntum.editorpick.entity.EditorPick;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * 에디터픽 데이터 접근 계층
 */
public interface EditorPickRepository
        extends JpaRepository<EditorPick, UUID> {

    /**
     * 삭제되지 않은 에디터픽 목록
     *
     * 관리자 및 공개 목록 조회에서 사용
     */
    Page<EditorPick> findByDeletedAtIsNull(
            Pageable pageable
    );

    /**
     * 관리자 에디터픽 제목 검색
     */
    Page<EditorPick>
    findByDeletedAtIsNullAndTitleContaining(
            String title,
            Pageable pageable
    );

    /**
     * 삭제되지 않은 에디터픽 단건 조회
     */
    Optional<EditorPick> findByIdAndDeletedAtIsNull(
            UUID editorPickId
    );

    /**
     * 수정 및 삭제용 잠금 조회
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT ep
        FROM EditorPick ep
        WHERE ep.id = :editorPickId
          AND ep.deletedAt IS NULL
        """)
    Optional<EditorPick> findByIdForUpdate(
            @Param("editorPickId") UUID editorPickId
    );

    /**
     * 연결 프로그램만 변경된 경우 등
     * 상위 에디터픽의 수정 감사 정보 갱신
     *
     * 벌크 UPDATE이므로 일반 JPA Auditing이
     * 자동 실행되지 않아 값을 직접 전달한다.
     */
    @Modifying(
            flushAutomatically = true,
            clearAutomatically = true
    )
    @Query("""
        UPDATE EditorPick ep
        SET ep.updatedAt = :updatedAt,
            ep.updatedBy = :updatedBy
        WHERE ep.id = :editorPickId
          AND ep.deletedAt IS NULL
        """)
    int updateModifiedAudit(
            @Param("editorPickId") UUID editorPickId,
            @Param("updatedAt") LocalDateTime updatedAt,
            @Param("updatedBy") UUID updatedBy
    );


    /**
     * 탈퇴 사용자의 에디터픽 생성자 정보 치환
     */
    @Modifying(flushAutomatically = true)
    @Query("""
    UPDATE EditorPick ep
    SET ep.createdBy = :withdrawnUuid
    WHERE ep.createdBy = :userId
    """)
    void replaceCreatedByWith(
            @Param("userId") UUID userId,
            @Param("withdrawnUuid") UUID withdrawnUuid
    );

    /**
     * 탈퇴 사용자의 에디터픽 수정자 정보 치환
     */
    @Modifying(flushAutomatically = true)
    @Query("""
    UPDATE EditorPick ep
    SET ep.updatedBy = :withdrawnUuid
    WHERE ep.updatedBy = :userId
    """)
    void replaceUpdatedByWith(
            @Param("userId") UUID userId,
            @Param("withdrawnUuid") UUID withdrawnUuid
    );

    /**
     * 탈퇴 사용자의 에디터픽 삭제자 정보 치환
     */
    @Modifying(flushAutomatically = true)
    @Query("""
    UPDATE EditorPick ep
    SET ep.deletedBy = :withdrawnUuid
    WHERE ep.deletedBy = :userId
    """)
    void replaceDeletedByWith(
            @Param("userId") UUID userId,
            @Param("withdrawnUuid") UUID withdrawnUuid
    );

}
