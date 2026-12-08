
package com.digniche.muntum.editorpick.service;

import com.digniche.muntum.editorpick.entity.EditorPick;
import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import com.digniche.muntum.global.storage.ImageStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Service
@RequiredArgsConstructor
public class EditorPickImageService {

    private final ImageStorageService imageStorageService;

    private static final String DIRECTORY = "editor-pick";

    private static final int MAX_IMAGE_BYTES =
            10 * 1024 * 1024;

    /**
     * 등록용 이미지 준비
     */
    public PreparedImage prepareRequiredImage(
            MultipartFile image
    ) {
        if (image == null) {
            throw new BusinessException(
                    ErrorCode.EDITOR_PICK_IMAGE_REQUIRED
            );
        }

        return prepareImage(image);
    }

    /**
     * 수정용 이미지 준비
     * 미전송이면 null 반환
     */
    public PreparedImage prepareOptionalImage(
            MultipartFile image
    ) {
        if (image == null) {
            return null;
        }

        return prepareImage(image);
    }

    /**
     * 이미지 검증 및 안전한 MultipartFile 생성
     */
    private PreparedImage prepareImage(
            MultipartFile image
    ) {
        // 1. 빈 파일 검증
        if (image.isEmpty()) {
            throw new BusinessException(
                    ErrorCode.INVALID_IMAGE_FILE
            );
        }

        // 2. 신고된 파일 크기 검증
        if (image.getSize() > MAX_IMAGE_BYTES) {
            throw new BusinessException(
                    ErrorCode.FILE_SIZE_EXCEEDED
            );
        }

        // 3. 허용 Content-Type 및 서버 저장 파일명
        String contentType = image.getContentType();

        if (contentType == null) {
            throw new BusinessException(
                    ErrorCode.UNSUPPORTED_IMAGE_TYPE
            );
        }

        String filename = switch (contentType) {
            case "image/jpeg" -> "cover.jpg";
            case "image/png" -> "cover.png";
            case "image/webp" -> "cover.webp";
            case "image/gif" -> "cover.gif";

            default -> throw new BusinessException(
                    ErrorCode.UNSUPPORTED_IMAGE_TYPE
            );
        };

        // 4. 실제 파일 데이터 읽기
        byte[] data;

        try (InputStream inputStream =
                     image.getInputStream()) {

            data = inputStream.readNBytes(
                    MAX_IMAGE_BYTES + 1
            );

        } catch (IOException e) {
            throw new BusinessException(
                    ErrorCode.IMAGE_UPLOAD_FAILED,
                    e
            );
        }

        // 5. 실제로 읽은 크기 재검증
        if (data.length > MAX_IMAGE_BYTES) {
            throw new BusinessException(
                    ErrorCode.FILE_SIZE_EXCEEDED
            );
        }

        if (data.length == 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_IMAGE_FILE
            );
        }

        // 6. 파일 실제 형식 및 해상도 검증
        try {
            EditorPickImageContentValidator.validate(
                    data,
                    contentType
            );
        } catch (IOException | RuntimeException e) {
            throw new BusinessException(
                    ErrorCode.INVALID_IMAGE_FILE,
                    e
            );
        }

        // 7. 검증한 데이터와 안전한 파일명으로 구성
        return new PreparedImage(
                data,
                filename,
                contentType
        );
    }

    /**
     * 검증 완료 이미지 업로드
     * 반드시 쓰기 트랜잭션 안에서 호출
     */
    public String uploadForChange(
            PreparedImage image,
            String oldImageUrl
    ) {
        if (image == null) {
            throw new BusinessException(
                    ErrorCode.EDITOR_PICK_IMAGE_REQUIRED
            );
        }

        if (!TransactionSynchronizationManager
                .isActualTransactionActive()
                || !TransactionSynchronizationManager
                .isSynchronizationActive()
                || TransactionSynchronizationManager
                .isCurrentTransactionReadOnly()) {

            throw new IllegalStateException(
                    "에디터픽 이미지 업로드에는 "
                            + "쓰기 트랜잭션이 필요합니다."
            );
        }

        String newImageUrl =
                imageStorageService.upload(
                        image,
                        DIRECTORY
                );

        // 기존 저장소의 정상 반환 계약 위반 방어
        if (newImageUrl == null
                || newImageUrl.isBlank()) {

            log.warn(
                    "[EDITOR_PICK_IMAGE_URL_MISSING]"
                            + " 업로드 결과 확인 필요"
            );

            throw new BusinessException(
                    ErrorCode.IMAGE_STORAGE_FAILED
            );
        }

        try {
            registerImageCleanup(
                    newImageUrl,
                    oldImageUrl
            );

        } catch (RuntimeException e) {

            if (!newImageUrl.equals(oldImageUrl)) {
                deleteSafely(newImageUrl);
            }

            throw e;
        }

        // 콜백 등록 후 길이 검사:
        // 실패 시 신규 이미지도 정리할 수 있음
        if (newImageUrl.length()
                > EditorPick.MAX_IMAGE_URL_LENGTH) {

            throw new BusinessException(
                    ErrorCode.IMAGE_STORAGE_FAILED
            );
        }

        return newImageUrl;
    }

    /**
     * DB 트랜잭션 완료 시점에 이미지 정리
     */
    private void registerImageCleanup(
            String newImageUrl,
            String oldImageUrl
    ) {
        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCompletion(int status) {

                                if (newImageUrl.equals(oldImageUrl)) {
                                    return;
                                }

                                if (status == STATUS_COMMITTED) {

                                    // 새 URL 확정 후 기존 이미지 정리
                                    deleteSafely(oldImageUrl);

                                } else if (status == STATUS_ROLLED_BACK) {

                                    // 롤백 시 새 이미지 정리
                                    deleteSafely(newImageUrl);

                                } else {

                                    // 결과 불명 시 양쪽 이미지 유지
                                    log.warn(
                                            "[EDITOR_PICK_IMAGE_TX_UNKNOWN]"
                                                    + " oldUrl={}, newUrl={}",
                                            oldImageUrl,
                                            newImageUrl
                                    );
                                }
                            }
                        });
    }

    /**
     * 이미지 정리 실패가 DB 결과를 변경하지 않도록 처리
     */
    private void deleteSafely(String imageUrl) {

        if (imageUrl == null || imageUrl.isBlank()) {
            return;
        }

        try {
            imageStorageService.delete(imageUrl);

        } catch (Exception e) {

            log.warn(
                    "[EDITOR_PICK_IMAGE_CLEANUP_FAILED]"
                            + " 수동 정리 필요: {}",
                    imageUrl,
                    e
            );
        }
    }

    /**
     * 검증을 완료한 이미지
     *
     * 기존 ImageStorageService가 MultipartFile을
     * 전달받으므로 동일 인터페이스를 구현한다.
     */
    public static final class PreparedImage
            implements MultipartFile {

        private final byte[] data;
        private final String filename;
        private final String contentType;

        // 외부에서 검증 없이 직접 생성할 수 없도록 제한
        private PreparedImage(
                byte[] data,
                String filename,
                String contentType
        ) {
            this.data = data;
            this.filename = filename;
            this.contentType = contentType;
        }

        @Override
        public String getName() {
            return "image";
        }

        @Override
        public String getOriginalFilename() {
            return filename;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean isEmpty() {
            return data.length == 0;
        }

        @Override
        public long getSize() {
            return data.length;
        }

        @Override
        public byte[] getBytes() {
            return data.clone();
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(data);
        }

        @Override
        public void transferTo(
                File destination
        ) throws IOException {
            Files.write(
                    destination.toPath(),
                    data
            );
        }

        @Override
        public void transferTo(
                Path destination
        ) throws IOException {
            Files.write(
                    destination,
                    data
            );
        }
    }
}
