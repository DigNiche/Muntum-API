package com.digniche.muntum.program.service.vibemate;

import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.user.entity.UserRole;
import com.digniche.muntum.user.entity.UserStatus;

import java.time.Duration;
import java.util.List;

/**
 * [정책 정의] '취향이 비슷한 유저'가 가진 프로그램 추천 정책 관리 클래스
 * - '취향이 비슷한 유저' = '취향 메이트'. Vibe Mate로 칭함
 */
public final class VibeMatePolicy {

    private VibeMatePolicy() { }

    // 1단계 취향 메이트 기준: 나와 겹친 취향 키워드(ACTIVE)가 최소 N개 이상이어야 함
    public static final long MIN_SHARED_TASTE_KEYWORDS = 2;
    // 스크랩 이력이 있는(= 스크랩을 보유한) 취향 메이트는 최소 N명이어야 함
    public static final long MIN_VIBEMATE_WITH_SCRAP = 3;
    // 프로그램 하나를 최소 N명의 취향 메이트가 스크랩해야 함
    public static final long MIN_VIBEMATE_SCRAPPERS_PER_PROGRAM = 2;
    // 추천 프로그램 수가 N개보다 적으면 2단계(같은 프로그램을 스크랩한 사용자로 넓히기)로 감
    public static final int EXPANSION_THRESHOLD = 4;

    // 2단계 확장된 취향 메이트 기준: 나와 같은 프로그램을 최소 N개 이상 스크랩해야 함
    public static final long MIN_SHARED_SCRAPS = 2;
    // 2단계 확장된 취향 메이트를 찾을 때, 공통 스크랩을 비교할 때 허용되는 프로그램 상태(추천 후보는 운영 중만)
    public static final List<ProgramStatus> SHARED_SCRAP_PROGRAM_STATUSES = List.of(ProgramStatus.ACTIVE, ProgramStatus.ENDED);
    // 취향 메이트 및 집계 제외 대상 사용자 역할
    public static final UserRole EXCLUDED_USER_ROLE = UserRole.MANAGER;
    // 집계 대상 사용자 상태
    public static final UserStatus COUNTED_USER_STATUS = UserStatus.ACTIVE;
    // 집계 대상 스크랩의 프로그램 상태 (M, O, m_p, o_p, 추천 후보)
    public static final ProgramStatus COUNTED_PROGRAM_STATUS = ProgramStatus.ACTIVE;

    // 프로그램 최종 추천 결과가 최소 N개보다 작으면 빈 결과로 반환
    public static final int MIN_FINAL_MATCHED_PROGRAMS = 1;


    // O, o_p 스냅샷: 서버 시작 뒤 첫 갱신까지(초). 그 전에는 요청마다 DB에서 센다
    public static final long SNAPSHOT_INITIAL_DELAY_SECONDS = 30;
    // O, o_p 스냅샷: 갱신 간격(초). 직전 갱신이 끝난 때부터 센다
    public static final long SNAPSHOT_REFRESH_SECONDS = 300;
    // 이보다 오래된 스냅샷은 쓰지 않고 요청마다 DB에서 센다 (갱신이 연달아 실패하거나 밀린 경우)
    public static final Duration SNAPSHOT_MAX_AGE = Duration.ofMinutes(15);

}
