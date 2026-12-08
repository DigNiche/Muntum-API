package com.digniche.muntum.program.repository;

import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.programreaction.entity.ReactionType;
import com.digniche.muntum.scrap.entity.Scrap;
import com.digniche.muntum.user.entity.UserRole;
import com.digniche.muntum.user.entity.UserStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * '취향이 비슷한 유저'가 스크랩한 프로그램 기반 추천 알고리즘이 필요로 하는 집계 조회
 * - 스크랩 행 수 = 사용자 수 (scraps의 (user_id, program_id) 유니크 제약)
 * - IN 목록이 빈 컬렉션이면 호출하지 않음
 */
public interface VibeMateQueryRepository extends Repository<Scrap, UUID> {

    /**
     * 나와 취향 키워드(Active)가 {minShared}개 이상 겹치는 사용자 ID 목록 조회
     * - 1단계 취향 메이트 찾기 : MANAGER/나 제외, 사용자별로 내가 설정한 취향 키워드와 사용자의 취향 키워드 중 몇 개가 겹치는지, 특정 개수 이상 겹치는 사용자 조회
     */
    @Query("""
            SELECT u.id
            FROM UserKeyword uk
            JOIN uk.user u
            JOIN uk.keyword k
            WHERE k.id IN :keywordIds
            AND k.active = true
            AND k.deletedAt IS NULL
            AND u.id <> :userId
            AND u.status = :userStatus
            AND u.role <> :excludedRole
            GROUP BY u.id
            HAVING COUNT(uk) >= :minShared
            """)
    List<UUID> findVibeMateIds(@Param("userId") UUID userId,
                               @Param("keywordIds") Collection<UUID> keywordIds,
                               @Param("minShared") long minShared,
                               @Param("userStatus") UserStatus userStatus,
                               @Param("excludedRole") UserRole excludedRole);


    /**
     * 내가 스크랩한 프로그램 중 {minShared}개 이상을 함께 스크랩한 집계 대상 사용자 ID 목록 조회
     * - 2단계 취향 메이트 확장해서 찾기
     * - 운영 중 + 종료된 프로그램 중
     */
    @Query("""
            SELECT u.id
            FROM Scrap s
            JOIN s.user u
            JOIN s.program p
            WHERE p.id IN (SELECT ms.program.id FROM Scrap ms WHERE ms.user.id = :userId)
            AND p.status IN :programStatuses
            AND p.deletedAt IS NULL
            AND u.id <> :userId
            AND u.status = :userStatus
            AND u.role <> :excludedRole
            GROUP BY u.id
            HAVING COUNT(s) >= :minShared
            """)
    List<UUID> findCoScrapVibeMateIds(@Param("userId") UUID userId,
                                      @Param("programStatuses") Collection<ProgramStatus> programStatuses,
                                      @Param("minShared") long minShared,
                                      @Param("userStatus") UserStatus userStatus,
                                      @Param("excludedRole") UserRole excludedRole);


    /**
     * 주어진 사용자 중 유효한 스크랩(programStatus + 삭제되지 않은)이 하나라도 있는 사용자 수 (M) 계산
     */
    @Query("""
            SELECT COUNT(DISTINCT s.user.id)
            FROM Scrap s
            JOIN s.program p
            WHERE s.user.id IN :userIds
            AND p.status = :programStatus
            AND p.deletedAt IS NULL
            """)
    long countScrappersAmong(@Param("userIds") Collection<UUID> userIds,
                             @Param("programStatus") ProgramStatus programStatus);

    /**
     * 주어진 사용자들이 {minCount}명 이상 담은 프로그램과 담은 사용자 수 (m_p) 계산
     */
    @Query("""
            SELECT p.id, p.createdAt, COUNT(s)
            FROM Scrap s
            JOIN s.program p
            WHERE s.user.id IN :userIds
            AND p.status = :programStatus
            AND p.deletedAt IS NULL
            GROUP BY p.id, p.createdAt
            HAVING COUNT(s) >= :minCount
            """)
    List<VibeMateProgramScrapCount> countScrapsByProgramAmong(@Param("userIds") Collection<UUID> userIds,
                                                              @Param("programStatus") ProgramStatus programStatus,
                                                              @Param("minCount") long minCount);


    /**
     * 내가 스크랩한 프로그램 ID 전체 (상태 무관) 목록 조회
     * - 내 제외 목록: 추천 대상 중 내가 이미 스크랩한 것 제외
     * - 후보 목록 없이 내가 스크랩한 것만 읽어옴
     */
    @Query("SELECT s.program.id FROM Scrap s WHERE s.user.id = :userId")
    List<UUID> findMyScrappedProgramIds(@Param("userId") UUID userId);

    /**
     * 내가 주어진 반응(싫어요)을 남긴 프로그램 ID 전체 목록 조회
     * - 내 제외 목록: 내가 싫어요 한 프로그램 제외
     */
    @Query("""
            SELECT r.program.id
            FROM ProgramReaction r
            WHERE r.user.id = :userId
            AND r.reactionType = :reactionType
            """)
    List<UUID> findMyReactedProgramIds(@Param("userId") UUID userId,
                                       @Param("reactionType") ReactionType reactionType);


    /**
     * 나를 뺀 집계 대상 스크랩 사용자 수 (O) 계산
     * - 실시간 계산: 스냅샷이 없을 때 요청마다 사용
     */
    @Query("""
            SELECT COUNT(DISTINCT u.id)
            FROM Scrap s
            JOIN s.user u
            JOIN s.program p
            WHERE u.id <> :userId
            AND u.status = :userStatus
            AND u.role <> :excludedRole
            AND p.status = :programStatus
            AND p.deletedAt IS NULL
            """)
    long countEligibleScrappersExcluding(@Param("userId") UUID userId,
                                         @Param("userStatus") UserStatus userStatus,
                                         @Param("excludedRole") UserRole excludedRole,
                                         @Param("programStatus") ProgramStatus programStatus);

    /**
     * 주어진 프로그램별로, 나를 뺀 집계 대상 사용자의 스크랩 수 (o_p) 계산
     * - 프로그램 상태는 호출 전에 이미 걸러짐
     * - 실시간 계산: 스냅샷이 없을 때 요청마다 사용
     */
    @Query("""
            SELECT s.program.id, COUNT(s)
            FROM Scrap s
            JOIN s.user u
            WHERE s.program.id IN :programIds
            AND u.id <> :userId
            AND u.status = :userStatus
            AND u.role <> :excludedRole
            GROUP BY s.program.id
            """)
    List<ProgramScrapCount> countEligibleScrapsByProgram(@Param("programIds") Collection<UUID> programIds,
                                                         @Param("userId") UUID userId,
                                                         @Param("userStatus") UserStatus userStatus,
                                                         @Param("excludedRole") UserRole excludedRole);


    /**
     * 아무도 빼지 않은 전체 스크랩 사용자 수 (O_all) 계산
     * - 스냅샷용
     */
    @Query("""
            SELECT COUNT(DISTINCT u.id)
            FROM Scrap s
            JOIN s.user u
            JOIN s.program p
            WHERE u.status = :userStatus
            AND u.role <> :excludedRole
            AND p.status = :programStatus
            AND p.deletedAt IS NULL
            """)
    long countAllEligibleScrappers(@Param("userStatus") UserStatus userStatus,
                                   @Param("excludedRole") UserRole excludedRole,
                                   @Param("programStatus") ProgramStatus programStatus);


    /**
     * 프로그램별 집계 대상 아무도 빼지 않은 전체 스크랩 수 (o_p_all) 계산
     * - 스냅샷용
     * - 한 번도 스크랩되지 않은 프로그램은 조회되지 않음
     */
    @Query("""
            SELECT p.id, COUNT(s)
            FROM Scrap s
            JOIN s.user u
            JOIN s.program p
            WHERE u.status = :userStatus
            AND u.role <> :excludedRole
            AND p.status = :programStatus
            AND p.deletedAt IS NULL
            GROUP BY p.id
            """)
    List<ProgramScrapCount> countAllEligibleScrapsByProgram(@Param("userStatus") UserStatus userStatus,
                                                            @Param("excludedRole") UserRole excludedRole,
                                                            @Param("programStatus") ProgramStatus programStatus);


    /**
     * 나의 유효한 집계 대상 스크랩 수 계산
     * - 스냅샷 보정용
     * - 0보다 크면 나는 O_all에 포함되어 있음 (내 스크랩만 읽는다)
     */
    @Query("""
            SELECT COUNT(s)
            FROM Scrap s
            JOIN s.user u
            JOIN s.program p
            WHERE u.id = :userId
            AND u.status = :userStatus
            AND u.role <> :excludedRole
            AND p.status = :programStatus
            AND p.deletedAt IS NULL
            """)
    long countMyEligibleScraps(@Param("userId") UUID userId,
                               @Param("userStatus") UserStatus userStatus,
                               @Param("excludedRole") UserRole excludedRole,
                               @Param("programStatus") ProgramStatus programStatus);


    /**
     * 결과 변환: 최종 ID로 프로그램 Entity 조회
     * - 프로그램 상태 + 삭제되지 않음 (순서 보장 X)
     */
    @Query("SELECT p FROM Program p WHERE p.id IN :ids AND p.status = :status AND p.deletedAt IS NULL")
    List<Program> findProgramsByIdsAndStatus(@Param("ids") Collection<UUID> ids,
                                             @Param("status") ProgramStatus status);
}
