package com.digniche.muntum.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * 에러 코드 모음
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 사용자 인증
    EMAIL_ALREADY_EXISTS("A001", "이미 사용 중인 이메일입니다", HttpStatus.CONFLICT),
    USER_NOT_FOUND("A002", "존재하지 않는 사용자입니다", HttpStatus.NOT_FOUND),
    INVALID_PASSWORD("A003", "비밀번호가 일치하지 않습니다", HttpStatus.UNAUTHORIZED),
    INACTIVE_ACCOUNT("A004", "비활성화된 계정입니다", HttpStatus.FORBIDDEN),
    ACCESS_DENIED("A005", "접근 권한이 없습니다", HttpStatus.FORBIDDEN),
    INVALID_TOKEN("A006", "유효하지 않은 토큰입니다", HttpStatus.UNAUTHORIZED),
    EXPIRED_TOKEN("A007", "만료된 토큰입니다", HttpStatus.UNAUTHORIZED),
    NOT_AUTHENTICATED("A008", "인증되지 않은 사용자 입니다", HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_NOT_FOUND("A009", "Refresh Token이 존재하지 않습니다", HttpStatus.UNAUTHORIZED),
    INVALID_REFRESH_TOKEN("A010", "유효하지 않은 Refresh Token입니다", HttpStatus.UNAUTHORIZED),
    // 비밀번호 재설정
    VERIFICATION_CODE_EXPIRED("A011", "인증번호가 만료되었습니다. 다시 요청해주세요", HttpStatus.BAD_REQUEST),
    INVALID_VERIFICATION_CODE("A012", "인증번호가 일치하지 않습니다", HttpStatus.BAD_REQUEST),
    TOO_MANY_VERIFICATION_ATTEMPTS("A013", "인증 시도 횟수를 초과했습니다. 다시 요청해주세요", HttpStatus.TOO_MANY_REQUESTS),
    INVALID_RESET_TOKEN("A014", "유효하지 않거나 만료된 요청입니다. 처음부터 다시 시도해주세요", HttpStatus.BAD_REQUEST),
    // 소셜 로그인
    PASSWORD_LOGIN_NOT_AVAILABLE( "A015", "소셜 로그인으로 가입한 계정입니다. 해당 소셜 로그인으로 로그인해 주세요.", HttpStatus.BAD_REQUEST),
    INVALID_SOCIAL_TOKEN("A016", "유효하지 않은 소셜 로그인 토큰입니다", HttpStatus.UNAUTHORIZED),
    SOCIAL_EMAIL_REQUIRED("A017", "소셜 로그인에 이메일 정보가 필요합니다", HttpStatus.BAD_REQUEST),
    UNSUPPORTED_SOCIAL_PROVIDER("A018", "지원하지 않는 소셜 로그인 제공자입니다", HttpStatus.BAD_REQUEST),
    APPLE_TOKEN_EXCHANGE_FAILED("A019", "Apple 인증 토큰 발급에 실패했습니다", HttpStatus.BAD_GATEWAY),
    APPLE_TOKEN_REVOKE_FAILED("A020", "Apple 인증 연결 해제에 실패했습니다", HttpStatus.BAD_GATEWAY),
    SOCIAL_REAUTHENTICATION_REQUIRED("A021", "소셜 로그인 재인증 정보가 필요합니다", HttpStatus.BAD_REQUEST),
    // 회원가입 시 이메일 인증
    INVALID_SIGNUP_TOKEN("A022", "이메일 인증이 만료되었습니다. 처음부터 다시 시도해주세요", HttpStatus.BAD_REQUEST),
    VERIFICATION_CODE_COOLDOWN("A023", "잠시 후 다시 요청해주세요", HttpStatus.TOO_MANY_REQUESTS),
    VERIFICATION_SEND_LIMIT_EXCEEDED("A024", "인증번호 발송 횟수를 초과했습니다. 24시간 후 다시 시도해주세요", HttpStatus.TOO_MANY_REQUESTS),
    KAKAO_API_UNAVAILABLE("A025", "카카오 인증 서버에 연결할 수 없습니다", HttpStatus.BAD_GATEWAY),
    INVALID_SOCIAL_SIGNUP_TICKET("A026", "소셜 회원가입 인증이 만료되었거나 유효하지 않습니다", HttpStatus.BAD_REQUEST),

    SOCIAL_SIGNUP_IN_PROGRESS("A027", "소셜 회원가입 요청을 처리 중입니다", HttpStatus.CONFLICT),
    SOCIAL_SIGNUP_CONFLICT("A028", "이미 가입된 소셜 계정이거나 계정 정보가 중복되었습니다. 다시 로그인해주세요", HttpStatus.CONFLICT),
    SOCIAL_SIGNUP_CONFIRMATION_FAILED("A029", "회원가입 처리 결과를 확인할 수 없습니다. 소셜 로그인부터 다시 시도해주세요", HttpStatus.SERVICE_UNAVAILABLE),
    SOCIAL_SIGNUP_REQUIRED("A030", "신규 소셜 회원은 약관 동의 후 가입해야 합니다", HttpStatus.CONFLICT),
    KAKAO_UNLINK_FAILED("A031", "카카오 인증 연결 해제에 실패했습니다", HttpStatus.BAD_GATEWAY),
    // 사용자 닉네임
    NICKNAME_ALREADY_EXISTS("U001", "이미 사용 중인 닉네임입니다", HttpStatus.CONFLICT),
    RESERVED_NICKNAME("U002", "사용할 수 없는 닉네임입니다", HttpStatus.BAD_REQUEST),

    // 사용자 약관 동의
    TERMS_NOT_FOUND("T001", "약관 동의 정보가 존재하지 않습니다", HttpStatus.NOT_FOUND),
    REQUIRED_TERMS_CANNOT_DISAGREE("T002", "필수 약관은 철회할 수 없습니다", HttpStatus.BAD_REQUEST),
    REQUIRED_TERMS_NOT_AGREED("T003", "필수 약관에 동의하지 않았습니다", HttpStatus.BAD_REQUEST),
    TERMS_VERSION_ALREADY_EXISTS("T004", "이미 존재하는 약관 버전입니다", HttpStatus.CONFLICT),
    ACTIVE_TERMS_NOT_FOUND("T005", "게시된 약관이 존재하지 않습니다", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_SIGNUP_CONSENT("T006", "유효하지 않은 회원가입 약관 동의 정보입니다", HttpStatus.BAD_REQUEST),
    TERMS_VERSION_MISMATCH("T007", "약관이 변경되었습니다. 최신 약관을 확인해주세요", HttpStatus.CONFLICT),
    INVALID_TERMS_CONSENT_UPDATE("T008", "유효하지 않은 약관 동의 변경 요청입니다", HttpStatus.BAD_REQUEST),
    OPTIONAL_TERMS_NOT_AVAILABLE("T009", "현재 동의할 수 있는 선택 약관이 없습니다", HttpStatus.CONFLICT),
    // 큐레이터 지원
    CURATOR_APPLICATION_NOT_FOUND("CA001", "존재하지 않는 지원서입니다", HttpStatus.NOT_FOUND),
    CURATOR_APPLICATION_ACCESS_DENIED("CA002", "해당 지원서에 접근할 권한이 없습니다", HttpStatus.FORBIDDEN),
    CURATOR_APPLICATION_ALREADY_PENDING("CA003", "이미 심사 중인 지원서가 있습니다", HttpStatus.CONFLICT),
    CURATOR_APPLICATION_INVALID_APPLICANT_ROLE("CA004", "큐레이터 지원은 관람객만 가능합니다", HttpStatus.FORBIDDEN),
    CURATOR_APPLICATION_STATUS_CHANGE_DENIED("CA005", "심사 중인 상태의 지원서만 상태 변경이 가능합니다", HttpStatus.BAD_REQUEST),
    INVALID_CURATOR_APPLICATION_STATUS_TRANSITION("CA006", "허용되지 않는 상태 변경입니다", HttpStatus.BAD_REQUEST),
    CURATOR_APPLICATION_REASON_REQUIRED("CA007", "반려 사유는 필수입니다", HttpStatus.BAD_REQUEST),
    CURATOR_APPLICATION_NOT_EDITABLE("CA008", "심사가 완료된 지원서는 수정할 수 없습니다", HttpStatus.CONFLICT),


    // 프로그램
    PROGRAM_NOT_FOUND("P001", "존재하지 않는 프로그램입니다", HttpStatus.NOT_FOUND),
    INVALID_PROGRAM_PERIOD("P002", "프로그램 종료일은 시작일보다 빠를 수 없습니다.", HttpStatus.BAD_REQUEST),
    INVALID_SEARCH_CONDITION("P003", "검색어 검색과 키워드 검색은 동시에 사용할 수 없습니다.", HttpStatus.BAD_REQUEST),
    INVALID_ACCESS_SECTION("P004", "Hot 필터 칩은 지도에서만 사용할 수 있습니다.", HttpStatus.BAD_REQUEST),
    INVALID_RESERVATION_TYPE("P005", "존재하지 않는 예약 방식입니다.", HttpStatus.BAD_REQUEST),

    // 이미지
    IMAGE_NOT_FOUND("I001", "존재하지 않는 이미지입니다.", HttpStatus.NOT_FOUND),
    IMAGE_UPLOAD_FAILED("I002", "이미지 파일 처리에 실패했습니다.", HttpStatus.INTERNAL_SERVER_ERROR), // Multipart Stream 읽기/전송 실패 시(업로드된 Byte 자체 못 읽음)
    IMAGE_STORAGE_UNAVAILABLE("I003", "이미지 저장소에 일시적으로 접근할 수 없습니다. 잠시 후 다시 시도해주세요", HttpStatus.SERVICE_UNAVAILABLE), // SdkClientException + S3 5XX/throttling
    IMAGE_STORAGE_FAILED("I004", "이미지 저장소 처리 중 오류가 발생했습니다", HttpStatus.INTERNAL_SERVER_ERROR), // S3 4XX (권한 및 버킷 설정), 그 외 SDK 예외
    INVALID_IMAGE_FILE("I005", "이미지 파일이 비어있거나 이미지 손상 등으로 유효하지 않습니다.", HttpStatus.BAD_REQUEST),
    TOO_MANY_PROGRAM_IMAGES("I006", "프로그램 공식 포스터 이미지는 최대 5개만 등록할 수 있습니다.", HttpStatus.BAD_REQUEST),
    UNSUPPORTED_IMAGE_TYPE("I007", "지원하지 않는 이미지 형식입니다.", HttpStatus.BAD_REQUEST),
    PROGRAM_IMAGE_REQUIRED("I008", "프로그램 공식 포스터 이미지는 최소 1개 등록해야 합니다.", HttpStatus.BAD_REQUEST),
    // 에디터픽
    EDITOR_PICK_NOT_FOUND("EP001", "존재하지 않는 에디터픽입니다", HttpStatus.NOT_FOUND),
    DUPLICATE_EDITOR_PICK_PROGRAM("EP002", "동일한 프로그램을 중복으로 연결할 수 없습니다", HttpStatus.BAD_REQUEST),
    INVALID_EDITOR_PICK_PROGRAM("EP003", "숨김 또는 삭제된 프로그램은 에디터픽에 연결할 수 없습니다", HttpStatus.BAD_REQUEST),
    EDITOR_PICK_IMAGE_REQUIRED("EP004", "에디터픽 대표 이미지를 등록해야 합니다", HttpStatus.BAD_REQUEST),

    // 큐레이션
    CURATION_NOT_FOUND("CU001", "존재하지 않는 큐레이션입니다", HttpStatus.NOT_FOUND),
    CURATION_ALREADY_EXISTS("CU002", "이미 해당 프로그램에 작성한 큐레이션이 있습니다", HttpStatus.CONFLICT),
    CURATION_NOT_EDITABLE("CU003", "현재 상태에서는 큐레이션을 수정할 수 없습니다", HttpStatus.CONFLICT),
    CURATION_ALREADY_REVIEWED("CU004", "이미 심사가 완료된 큐레이션입니다", HttpStatus.CONFLICT),
    CHANGE_REQUEST_REASON_REQUIRED("CU005", "수정요청 사유는 필수입니다", HttpStatus.BAD_REQUEST),
    TOO_MANY_CURATION_IMAGES("CU007", "큐레이션 이미지는 최대 5개까지 등록할 수 있습니다", HttpStatus.BAD_REQUEST),
    CURATION_IMAGE_NOT_FOUND("CU008", "존재하지 않는 큐레이션 이미지입니다", HttpStatus.NOT_FOUND),
    CURATION_NOT_DELETABLE("CU009", "현재 상태에서는 큐레이션을 삭제할 수 없습니다.", HttpStatus.CONFLICT),
    CURATION_NOT_RESUBMITTABLE("CU010", "수정요청 상태의 큐레이션만 다시 등록할 수 있습니다.", HttpStatus.CONFLICT),

    // 큐레이션 좋아요
    UNPUBLISHED_CURATION_NOT_LIKEABLE("CUL001", "비공개 큐레이션에는 좋아요를 사용할 수 없습니다", HttpStatus.CONFLICT),
    DELETED_PROGRAM_NOT_LIKEABLE("CUL002", "삭제된 프로그램의 큐레이션에는 좋아요를 사용할 수 없습니다", HttpStatus.CONFLICT),
    HIDDEN_PROGRAM_NOT_LIKEABLE("CUL003", "숨김 처리된 프로그램의 큐레이션에는 좋아요를 사용할 수 없습니다", HttpStatus.CONFLICT),
    CURATION_STATE_CHANGED("CUL004", "방금 전 큐레이션의 상태가 변경되었습니다. 다시 시도해주세요", HttpStatus.CONFLICT),

    // 카카오 GeoCoordinate
    ADDRESS_NOT_FOUD("G001", "주소를 찾을 수 없습니다.", HttpStatus.BAD_REQUEST),

    // 키워드
    KEYWORD_NOT_FOUND("K001", "존재하지 않는 키워드입니다", HttpStatus.BAD_REQUEST),
    KEYWORD_ALREADY_EXISTS("K002", "이미 존재하는 키워드입니다", HttpStatus.CONFLICT),
    INVALID_KEYWORD_TYPE("K003", "유효하지 않은 키워드 타입입니다", HttpStatus.BAD_REQUEST),

    // 스크랩
    SCRAP_NOT_FOUND("C001", "존재하지 않는 스크랩입니다", HttpStatus.NOT_FOUND),

    // 제보
    SUGGESTION_NOT_FOUND("S001", "존재하지 않는 제보입니다", HttpStatus.NOT_FOUND),
    SUGGESTION_ACCESS_DENIED("S002", "해당 제보에 접근할 권한이 없습니다", HttpStatus.FORBIDDEN),
    SUGGESTION_NOT_EDITABLE("S003", "검토가 시작된 제보는 수정할 수 없습니다", HttpStatus.CONFLICT),
    INVALID_SUGGESTION_STATUS_TRANSITION("S004", "허용되지 않는 상태 변경입니다", HttpStatus.BAD_REQUEST),

    // 공지사항
    ANNOUNCEMENT_NOT_FOUND("AN001", "존재하지 않는 공지사항입니다", HttpStatus.NOT_FOUND),
    ANNOUNCEMENT_ACCESS_DENIED("AN002", "공지사항에 접근할 권한이 없습니다", HttpStatus.FORBIDDEN),

    // 유효하지 않은 요청
    INVALID_REQUEST("007", "잘못된 요청입니다.", HttpStatus.BAD_REQUEST),
    FILE_SIZE_EXCEEDED("G002", "업로드 가능한 파일 크기를 초과했습니다", HttpStatus.PAYLOAD_TOO_LARGE),
    UNSUPPORTED_MEDIA_TYPE("G003", "지원하지 않는 요청 형식입니다.", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    RETRY_LATER("G004", "요청이 겹쳐 처리하지 못했습니다. 잠시 후 다시 시도해주세요", HttpStatus.SERVICE_UNAVAILABLE), // 데드락·락 대기 시간 초과 (같은 요청을 다시 보내면 됨)

    // 500~
    SERVER_ERROR("E001", "서버 오류가 발생했습니다", HttpStatus.INTERNAL_SERVER_ERROR);


    private final String code;
    private final String message;
    private final HttpStatus status;
}
