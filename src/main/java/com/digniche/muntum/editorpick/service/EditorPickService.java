
package com.digniche.muntum.editorpick.service;

import com.digniche.muntum.editorpick.dto.request.EditorPickRequest;
import com.digniche.muntum.editorpick.dto.response.EditorPickDetailResponse;
import com.digniche.muntum.editorpick.dto.response.EditorPickSummaryResponse;
import com.digniche.muntum.editorpick.dto.response.ManagerEditorPickDetailResponse;
import com.digniche.muntum.editorpick.dto.response.ManagerEditorPickSummaryResponse;
import com.digniche.muntum.editorpick.entity.EditorPick;
import com.digniche.muntum.editorpick.entity.EditorPickProgram;
import com.digniche.muntum.editorpick.repository.EditorPickProgramRepository;
import com.digniche.muntum.editorpick.repository.EditorPickRepository;
import com.digniche.muntum.global.PageResponse;
import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import com.digniche.muntum.keyword.repository.ProgramKeywordRepository;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.dto.response.ProgramKeywordResponse;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.repository.ProgramRepository;
import com.digniche.muntum.program.service.ProgramImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 에디터픽 관리 서비스
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EditorPickService {

    private final EditorPickRepository editorPickRepository;

    private final EditorPickProgramRepository
            editorPickProgramRepository;

    private final EditorPickImageService editorPickImageService;

    private final ProgramRepository programRepository;
    private final ProgramImageService programImageService;

    private final ProgramKeywordRepository
            programKeywordRepository;

    private static final Sort DEFAULT_SORT =
            Sort.by(Sort.Direction.DESC, "createdAt")
                    .and(
                            Sort.by(
                                    Sort.Direction.DESC,
                                    "id"
                            )
                    );

    /**
     * 관리자 에디터픽 등록
     */

    @Transactional
    public ManagerEditorPickDetailResponse create(
            EditorPickRequest request,
            MultipartFile image
    ) {
        // 1. 대표 이미지 검증 완료 객체 생성
        EditorPickImageService.PreparedImage preparedImage =
                editorPickImageService.prepareRequiredImage(
                        image
                );

        // 2. 연결 프로그램 검증
        List<Program> programs =
                validateAndGetPrograms(
                        request.programIds()
                );

        // 3. 검증 완료 이미지 업로드
        String imageUrl =
                editorPickImageService.uploadForChange(
                        preparedImage,
                        null
                );

        // 4. 에디터픽 엔티티 생성
        EditorPick editorPick = EditorPick.builder()
                .title(request.title())
                .description(request.description())
                .imageUrl(imageUrl)
                .build();

        // 5. 에디터픽 저장
        EditorPick savedEditorPick =
                editorPickRepository.saveAndFlush(
                        editorPick
                );

        // 6. 연결 프로그램 저장
        saveProgramLinks(
                savedEditorPick,
                programs
        );

        // 7. 상세 응답 생성
        return ManagerEditorPickDetailResponse.from(
                savedEditorPick,
                toProgramCards(programs)
        );
    }


    /**
     * 관리자 에디터픽 목록 및 제목 검색
     */
    public PageResponse<ManagerEditorPickSummaryResponse>
    getManagerList(
            String search,
            int page,
            int size
    ) {
        Pageable pageable =
                PageRequest.of(page, size, DEFAULT_SORT);

        Page<EditorPick> editorPicks;

        // 1. 검색어 유무에 따라 조회 메서드 선택
        if (search == null || search.isBlank()) {

            editorPicks =
                    editorPickRepository
                            .findByDeletedAtIsNull(pageable);

        } else {

            editorPicks =
                    editorPickRepository
                            .findByDeletedAtIsNullAndTitleContaining(
                                    search.trim(),
                                    pageable
                            );
        }

        // 2. 결과가 없는 경우
        if (editorPicks.isEmpty()) {

            Page<ManagerEditorPickSummaryResponse> emptyPage =
                    editorPicks.map(
                            editorPick ->
                                    ManagerEditorPickSummaryResponse.from(
                                            editorPick,
                                            0L
                                    )
                    );

            return PageResponse.from(emptyPage);
        }

        // 3. 현재 페이지에 포함된 에디터픽 ID 추출
        List<UUID> editorPickIds =
                editorPicks.getContent()
                        .stream()
                        .map(EditorPick::getId)
                        .toList();

        // 4. 연결 프로그램 개수 일괄 조회
        Map<UUID, Long> programCountMap =
                editorPickProgramRepository
                        .countByEditorPickIds(editorPickIds)
                        .stream()
                        .collect(
                                Collectors.toMap(
                                        EditorPickProgramRepository
                                                .ProgramCount::getEditorPickId,
                                        EditorPickProgramRepository
                                                .ProgramCount::getProgramCount
                                )
                        );

        // 5. 목록 Response DTO 변환
        Page<ManagerEditorPickSummaryResponse> response =
                editorPicks.map(
                        editorPick ->
                                ManagerEditorPickSummaryResponse.from(
                                        editorPick,
                                        programCountMap.getOrDefault(
                                                editorPick.getId(),
                                                0L
                                        )
                                )
                );

        return PageResponse.from(response);
    }

    /**
     * 관리자 에디터픽 상세
     */
    public ManagerEditorPickDetailResponse getManagerDetail(
            UUID editorPickId
    ) {
        EditorPick editorPick =
                getExistingEditorPick(editorPickId);

        return buildManagerDetail(editorPick);
    }

    /**
     * 공개 에디터픽 목록 조회
     *
     * - 삭제되지 않은 에디터픽만 조회
     * - 최신 등록순
     * - 피드 캐러셀 및 전체보기에서 공통 사용
     */
    public PageResponse<EditorPickSummaryResponse>
    getPublicList(
            int page,
            int size
    ) {
        // 1. 페이지 및 정렬 조건 생성
        Pageable pageable =
                PageRequest.of(
                        page,
                        size,
                        DEFAULT_SORT
                );

        // 2. 삭제되지 않은 에디터픽 조회
        Page<EditorPick> editorPicks =
                editorPickRepository
                        .findByDeletedAtIsNull(
                                pageable
                        );

        // 3. 공개 목록 DTO 변환
        Page<EditorPickSummaryResponse> response =
                editorPicks.map(
                        EditorPickSummaryResponse::from
                );

        // 4. 기존 공통 페이지 응답 형식 적용
        return PageResponse.from(response);
    }

    /**
     * 공개 에디터픽 상세 조회
     *
     * - 삭제되지 않은 에디터픽만 조회
     * - ACTIVE, ENDED 프로그램만 반환
     * - 연결 당시 표시 순서 유지
     */
    public EditorPickDetailResponse getPublicDetail(
            UUID editorPickId
    ) {
        // 1. 삭제되지 않은 에디터픽 조회
        EditorPick editorPick =
                getExistingEditorPick(
                        editorPickId
                );

        // 2. 공개 가능한 연결 프로그램만 조회
        List<Program> programs =
                editorPickProgramRepository
                        .findPublicByEditorPickId(
                                editorPickId,
                                ProgramStatus.PUBLIC_VIEWABLE
                        )
                        .stream()
                        .map(
                                EditorPickProgram::getProgram
                        )
                        .toList();

        // 3. 기존 프로그램 카드 응답으로 변환
        List<ProgramCardResponse> programCards =
                toProgramCards(programs);

        // 4. 공개 상세 응답 반환
        return EditorPickDetailResponse.from(
                editorPick,
                programCards
        );
    }

    /**
     * 관리자 에디터픽 수정
     */

    @Transactional
    public ManagerEditorPickDetailResponse update(
            UUID editorPickId,
            EditorPickRequest request,
            MultipartFile image,
            UUID managerId
    ) {
        // 1. 신규 이미지가 있다면 먼저 검증
        EditorPickImageService.PreparedImage preparedImage =
                editorPickImageService.prepareOptionalImage(
                        image
                );

        // 2. 동일 에디터픽 동시 수정/삭제 방지
        EditorPick editorPick =
                getEditorPickForUpdate(
                        editorPickId
                );

        // 3. 새로운 연결 프로그램 검증
        List<Program> programs =
                validateAndGetPrograms(
                        request.programIds()
                );

        // 4. 기존 이미지 유지 또는 교체
        String imageUrl =
                editorPick.getImageUrl();

        if (preparedImage != null) {

            imageUrl =
                    editorPickImageService.uploadForChange(
                            preparedImage,
                            editorPick.getImageUrl()
                    );
        }

        // 5. 기본 정보 수정
        editorPick.update(
                request.title(),
                request.description(),
                imageUrl
        );

        // 6. 기존 연결 전체 삭제
        editorPickProgramRepository
                .deleteAllByEditorPickId(
                        editorPickId
                );

        // 7. 새 연결 저장
        saveProgramLinks(
                editorPick,
                programs
        );

        // 8. 수정 감사 정보 갱신
        int updatedRows =
                editorPickRepository.updateModifiedAudit(
                        editorPickId,
                        LocalDateTime.now(),
                        managerId
                );

        if (updatedRows != 1) {
            throw new BusinessException(
                    ErrorCode.SERVER_ERROR
            );
        }

        // 9. 영속성 컨텍스트 초기화 후 재조회
        EditorPick updatedEditorPick =
                getExistingEditorPick(
                        editorPickId
                );

        return buildManagerDetail(
                updatedEditorPick
        );
    }

    /**
     * 관리자 에디터픽 논리 삭제
     */
    @Transactional
    public void delete(
            UUID editorPickId,
            UUID managerId
    ) {
        EditorPick editorPick =
                getEditorPickForUpdate(editorPickId);

        editorPick.softDelete(managerId);

        // Dirty Checking을 통해 deletedAt, deletedBy 반영
        // 연결 프로그램 및 대표 이미지 파일은 유지
    }

    /**
     * 삭제되지 않은 에디터픽 조회
     */
    private EditorPick getExistingEditorPick(
            UUID editorPickId
    ) {
        return editorPickRepository
                .findByIdAndDeletedAtIsNull(editorPickId)
                .orElseThrow(
                        () -> new BusinessException(
                                ErrorCode.EDITOR_PICK_NOT_FOUND
                        )
                );
    }

    /**
     * 수정 및 삭제를 위한 잠금 조회
     */
    private EditorPick getEditorPickForUpdate(
            UUID editorPickId
    ) {
        return editorPickRepository
                .findByIdForUpdate(editorPickId)
                .orElseThrow(
                        () -> new BusinessException(
                                ErrorCode.EDITOR_PICK_NOT_FOUND
                        )
                );
    }

    /**
     * 프로그램 목록 검증 및 요청 순서 유지
     */
    private List<Program> validateAndGetPrograms(
            List<UUID> programIds
    ) {
        // 1. 연결 프로그램 개수 및 null 검증
        if (programIds == null
                || programIds.size()
                < EditorPick.MIN_PROGRAM_COUNT
                || programIds.size()
                > EditorPick.MAX_PROGRAM_COUNT
                || programIds.stream()
                .anyMatch(Objects::isNull)) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST
            );
        }

        // 2. 동일 프로그램 중복 연결 방지
        if (new HashSet<>(programIds).size()
                != programIds.size()) {

            throw new BusinessException(
                    ErrorCode.DUPLICATE_EDITOR_PICK_PROGRAM
            );
        }

        // 3. 프로그램 일괄 조회 후 ID별 Map 구성
        Map<UUID, Program> programMap =
                programRepository.findAllById(programIds)
                        .stream()
                        .collect(
                                Collectors.toMap(
                                        Program::getId,
                                        Function.identity()
                                )
                        );

        // 4. 원본 요청 순서대로 프로그램 확인
        List<Program> orderedPrograms =
                new ArrayList<>();

        for (UUID programId : programIds) {

            Program program =
                    programMap.get(programId);

            if (program == null) {

                throw new BusinessException(
                        ErrorCode.PROGRAM_NOT_FOUND
                );
            }

            // ACTIVE, ENDED 상태만 연결 허용
            // 논리 삭제된 프로그램도 연결 불가
            if (program.getDeletedAt() != null
                    || !ProgramStatus.PUBLIC_VIEWABLE
                    .contains(program.getStatus())) {

                throw new BusinessException(
                        ErrorCode.INVALID_EDITOR_PICK_PROGRAM
                );
            }

            orderedPrograms.add(program);
        }

        return orderedPrograms;
    }

    /**
     * 에디터픽과 프로그램 연결 저장
     */
    private void saveProgramLinks(
            EditorPick editorPick,
            List<Program> programs
    ) {
        List<EditorPickProgram> links =
                new ArrayList<>();

        for (int i = 0; i < programs.size(); i++) {

            EditorPickProgram link =
                    EditorPickProgram.builder()
                            .editorPick(editorPick)
                            .program(programs.get(i))
                            .displayOrder(i + 1)
                            .build();

            links.add(link);
        }

        editorPickProgramRepository.saveAllAndFlush(links);
    }

    /**
     * 관리자 상세 응답 생성
     *
     * 관리자 조회에서는 기존 연결 프로그램을
     * 숨김/삭제 여부와 관계없이 확인할 수 있다.
     */
    private ManagerEditorPickDetailResponse buildManagerDetail(
            EditorPick editorPick
    ) {
        List<Program> programs =
                editorPickProgramRepository
                        .findAllByEditorPickId(
                                editorPick.getId()
                        )
                        .stream()
                        .map(EditorPickProgram::getProgram)
                        .toList();

        return ManagerEditorPickDetailResponse.from(
                editorPick,
                toProgramCards(programs)
        );
    }

    /**
     * 기존 프로그램 카드 응답 구조 재사용
     *
     * 이미지 및 키워드는 각각 IN 조회하여
     * N+1 문제를 방지한다.
     */
    private List<ProgramCardResponse> toProgramCards(
            List<Program> programs
    ) {
        if (programs.isEmpty()) {
            return List.of();
        }

        List<UUID> programIds =
                programs.stream()
                        .map(Program::getId)
                        .toList();

        // 프로그램 썸네일 일괄 조회
        Map<UUID, String> thumbnailMap =
                programImageService
                        .getThumbnailMap(programIds);

        // 프로그램 키워드 일괄 조회
        Map<UUID, List<ProgramKeywordResponse>> keywordMap =
                programKeywordRepository
                        .findByProgramIdIn(programIds)
                        .stream()
                        .collect(
                                Collectors.groupingBy(
                                        pk -> pk.getProgram().getId(),
                                        Collectors.mapping(
                                                ProgramKeywordResponse::from,
                                                Collectors.toList()
                                        )
                                )
                        );

        // 기존 ProgramCardResponse.from() 사용
        // 프로그램의 연결 순서는 그대로 유지
        return programs.stream()
                .map(
                        program ->
                                ProgramCardResponse.from(
                                        program,
                                        thumbnailMap.get(
                                                program.getId()
                                        ),
                                        keywordMap.getOrDefault(
                                                program.getId(),
                                                List.of()
                                        )
                                )
                )
                .toList();
    }
}
