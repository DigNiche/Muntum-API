package com.digniche.muntum.program.controller;

import com.digniche.muntum.global.ApiResponse;
import com.digniche.muntum.global.PageResponse;
import com.digniche.muntum.global.security.UserPrincipal;
import com.digniche.muntum.program.dto.response.MostSelectedTasteCardResponse;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.dto.response.VibeMateProgramPageResponse;
import com.digniche.muntum.program.service.ProgramQueryService;
import com.digniche.muntum.program.service.VibeMateProgramService;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 프로그램 조회 컨트롤러
 * - 목적별(섹션별) 프로그램 조회 API
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/programs")
public class ProgramQueryController {

    private final ProgramQueryService programQueryService;
    private final VibeMateProgramService vibeMateProgramService;

    /**
     * 모든 사용자의 취향으로 가장 많이 선택된 키워드를 가진 순으로 프로그램 정렬하여 목록 조회
     * - 키워드를 취향으로 고른 사용자 수 기준으로 키워드에 순위 부여하고, 높은 순위의 키워드를 가진 프로그램일수록 앞에 정렬
     */
    @GetMapping("/most-selected-tastes")
    public ResponseEntity<ApiResponse<PageResponse<ProgramCardResponse>>> getPopularTastePrograms(
            @PageableDefault(size = 20) Pageable pageable
    ) {
        PageResponse<ProgramCardResponse> response = programQueryService.getMostSelectedTastePrograms(pageable);
        return ResponseEntity.ok(ApiResponse.success("많은 사용자가 선택한 취향 키워드 순 프로그램 목록 조회에 성공했습니다.", response));
    }

    /**
     * 취향 키워드 랜덤 카드 조회
     * - 비로그인 탐색 탭의 카드 애니메이션용. 많이 선택된 취향 키워드마다 프로그램 하나를 랜덤으로 준다
     */
    @GetMapping("/most-selected-tastes-random")
    public ResponseEntity<ApiResponse<List<MostSelectedTasteCardResponse>>> getMostSelectedTasteCards(
            @RequestParam(defaultValue = "15")
            @Min(value = 1, message = "size는 1 이상이어야 합니다") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success("취향 키워드 카드 조회에 성공했습니다.", programQueryService.getMostSelectedTasteCards(size)));
    }

    /**
     * 섹션별 목록 조회 : 스크랩 많은 순
     * - 지금 주목 받는 섹션용
     */
    @GetMapping("/hot")
    public ResponseEntity<ApiResponse<PageResponse<ProgramCardResponse>>> getHotPrograms(
            @PageableDefault(size = 20) Pageable pageable
    ) {
        PageResponse<ProgramCardResponse> response = programQueryService.getProgramsByMostScrapped(pageable);
        return ResponseEntity.ok(ApiResponse.success("스크랩 많은 프로그램 목록 조회에 성공했습니다.", response));
    }


    /**
     * 취향이 비슷한 유저(Vibe Mate)들이 많이(계산 로직 있음) 스크랩한 프로그램들을 기반으로 프로그램을 추천하는 섹션
     * - 로그인한 유저가 볼 수 있는 섹션
     * - Vibe mate(키워드 2개 이상 겹침, 부족하면 같은 프로그램 2개 이상 스크랩한 분까지)가 전체보다 더 많이 담은 운영 중 프로그램을, 그들이 많이 담은 순으로 정렬
     */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/me/vibe-mate-recommend")
    public ResponseEntity<ApiResponse<VibeMateProgramPageResponse>> getSimilarUsersScrapPrograms(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PageableDefault(size = 10) Pageable pageable
    ) {
        // 정렬은 추천 로직이 정하므로 sort는 넘기지 않는다
        VibeMateProgramPageResponse response = vibeMateProgramService.getSimilarUsersScrapPrograms(
                userPrincipal.getUserId(), pageable.getPageNumber(), pageable.getPageSize());
        return ResponseEntity.ok(ApiResponse.success("취향이 비슷한 유저 스크랩 프로그램 목록 조회에 성공했습니다.", response));
    }
}
