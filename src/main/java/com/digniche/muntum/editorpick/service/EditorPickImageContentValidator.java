
package com.digniche.muntum.editorpick.service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;

final class EditorPickImageContentValidator {

    private static final int MAX_SIDE = 8192;
    private static final long MAX_PIXELS = 16_000_000L;

    private EditorPickImageContentValidator() {}

    /**
     * Content-Type과 실제 이미지 내용 검증
     */
    static void validate(
            byte[] data,
            String contentType
    ) throws IOException {

        // WebP는 기본 JDK 디코더가 없으므로
        // 별도의 컨테이너 구조 검사 수행
        if ("image/webp".equals(contentType)) {
            validateWebp(data);
            return;
        }

        String expected = switch (contentType) {
            case "image/jpeg" -> "JPEG";
            case "image/png" -> "PNG";
            case "image/gif" -> "GIF";
            default -> throw new IOException(
                    "Unsupported image type"
            );
        };

        // GIF 전체 캔버스 해상도 검증
        if ("GIF".equals(expected)) {
            if (data.length < 13
                    || !(tag(data, 0, "GIF87a")
                    || tag(data, 0, "GIF89a"))) {

                throw new IOException(
                        "Invalid GIF header"
                );
            }

            checkDimensions(
                    u16(data, 6),
                    u16(data, 8)
            );
        }

        try (var stream =
                     new MemoryCacheImageInputStream(
                             new ByteArrayInputStream(data)
                     )) {

            Iterator<ImageReader> readers =
                    ImageIO.getImageReaders(stream);

            if (!readers.hasNext()) {
                throw new IOException(
                        "Unknown image format"
                );
            }

            ImageReader reader = readers.next();

            try {
                // 실제 이미지 형식과 요청 형식 비교
                if (!expected.equalsIgnoreCase(
                        reader.getFormatName())) {

                    throw new IOException(
                            "Image type mismatch"
                    );
                }

                stream.seek(0);
                reader.setInput(stream, true, true);

                // 디코딩 전에 해상도를 검사
                checkDimensions(
                        reader.getWidth(0),
                        reader.getHeight(0)
                );

                // 첫 번째 이미지 또는 프레임 디코딩
                BufferedImage decoded = reader.read(0);

                if (decoded == null) {
                    throw new IOException(
                            "Image decoding failed"
                    );
                }

                decoded.flush();

            } finally {
                reader.dispose();
            }
        }
    }

    /**
     * WebP RIFF 컨테이너 및 주요 이미지 헤더 검사
     *
     * 압축된 픽셀 전체를 디코딩하지는 않는다.
     */
    private static void validateWebp(
            byte[] data
    ) throws IOException {

        if (data.length < 20
                || !tag(data, 0, "RIFF")
                || !tag(data, 8, "WEBP")
                || u32(data, 4) + 8 != data.length) {

            throw new IOException(
                    "Invalid WebP container"
            );
        }

        boolean hasImage = false;
        boolean extended = false;
        boolean animated = false;

        // RIFF의 각 데이터 청크 검사
        for (int offset = 12;
             offset < data.length; ) {

            if (data.length - offset < 8) {
                throw new IOException(
                        "Invalid WebP chunk"
                );
            }

            long size = u32(data, offset + 4);
            int start = offset + 8;

            // RIFF 청크는 홀수 바이트일 때
            // 패딩 1바이트를 포함
            long next =
                    start + size + (size & 1L);

            if (next > data.length) {
                throw new IOException(
                        "Truncated WebP chunk"
                );
            }

            // Extended WebP
            if (tag(data, offset, "VP8X")) {

                if (offset != 12 || size != 10) {
                    throw new IOException(
                            "Invalid VP8X header"
                    );
                }

                extended = true;
                animated = (data[start] & 2) != 0;

                checkDimensions(
                        1 + u24(data, start + 4),
                        1 + u24(data, start + 7)
                );

                // Lossy WebP
            } else if (tag(data, offset, "VP8 ")) {

                if (size < 10
                        || (data[start] & 1) != 0
                        || (data[start + 3] & 255) != 0x9d
                        || (data[start + 4] & 255) != 0x01
                        || (data[start + 5] & 255) != 0x2a) {

                    throw new IOException(
                            "Invalid VP8 header"
                    );
                }

                checkDimensions(
                        u16(data, start + 6) & 0x3fff,
                        u16(data, start + 8) & 0x3fff
                );

                hasImage = true;

                // Lossless WebP
            } else if (tag(data, offset, "VP8L")) {

                if (size < 5
                        || (data[start] & 255) != 0x2f) {

                    throw new IOException(
                            "Invalid VP8L header"
                    );
                }

                long bits = u32(data, start + 1);

                if ((bits >>> 29) != 0) {
                    throw new IOException(
                            "Invalid VP8L version"
                    );
                }

                checkDimensions(
                        1 + (int) (bits & 0x3fff),
                        1 + (int) (
                                (bits >>> 14) & 0x3fff
                        )
                );

                hasImage = true;

                // Animated WebP frame
            } else if (tag(data, offset, "ANMF")) {

                if (!extended
                        || !animated
                        || size < 24) {

                    throw new IOException(
                            "Invalid WebP frame"
                    );
                }

                checkDimensions(
                        1 + u24(data, start + 6),
                        1 + u24(data, start + 9)
                );

                validateWebpFrame(data, start, (int) (start + size));

                hasImage = true;
            }

            offset = (int) next;
        }

        if (!hasImage) {
            throw new IOException(
                    "WebP image data missing"
            );
        }
    }
    private static void validateWebpFrame(
            byte[] data, int start, int end
    ) throws IOException {
        boolean hasImage = false;
        int frameWidth = 1 + u24(data, start + 6);
        int frameHeight = 1 + u24(data, start + 9);

        for (int offset = start + 16; offset < end; ) {
            if (end - offset < 8) {
                throw new IOException("Invalid WebP frame chunk");
            }

            long size = u32(data, offset + 4);
            int payload = offset + 8;
            long next = payload + size + (size & 1L);

            if (next > end) {
                throw new IOException("Truncated WebP frame chunk");
            }

            int width;
            int height;

            if (tag(data, offset, "VP8 ")) {
                if (size < 10
                        || (data[payload] & 1) != 0
                        || (data[payload + 3] & 255) != 0x9d
                        || (data[payload + 4] & 255) != 0x01
                        || (data[payload + 5] & 255) != 0x2a) {
                    throw new IOException("Invalid VP8 frame header");
                }

                width = u16(data, payload + 6) & 0x3fff;
                height = u16(data, payload + 8) & 0x3fff;

            } else if (tag(data, offset, "VP8L")) {
                if (size < 5 || (data[payload] & 255) != 0x2f) {
                    throw new IOException("Invalid VP8L frame header");
                }

                long bits = u32(data, payload + 1);

                if ((bits >>> 29) != 0) {
                    throw new IOException("Invalid VP8L frame version");
                }

                width = 1 + (int) (bits & 0x3fff);
                height = 1 + (int) ((bits >>> 14) & 0x3fff);

            } else {
                offset = (int) next;
                continue;
            }

            if (hasImage
                    || width != frameWidth
                    || height != frameHeight) {
                throw new IOException("Invalid WebP frame image");
            }

            hasImage = true;
            offset = (int) next;
        }

        if (!hasImage) {
            throw new IOException("WebP frame image data missing");
        }
    }
    /**
     * 가로, 세로, 전체 픽셀 개수 검증
     */
    private static void checkDimensions(
            int width,
            int height
    ) throws IOException {

        if (width <= 0
                || height <= 0
                || width > MAX_SIDE
                || height > MAX_SIDE
                || (long) width * height > MAX_PIXELS) {

            throw new IOException(
                    "Image dimensions exceed limit"
            );
        }
    }

    /**
     * 지정 위치에 특정 ASCII 식별자가 있는지 확인
     */
    private static boolean tag(
            byte[] data,
            int offset,
            String value
    ) {
        if (offset < 0
                || offset > data.length - value.length()) {
            return false;
        }

        for (int i = 0; i < value.length(); i++) {
            if ((data[offset + i] & 255)
                    != value.charAt(i)) {

                return false;
            }
        }

        return true;
    }

    /**
     * Little-endian 16bit unsigned integer
     */
    private static int u16(
            byte[] data,
            int offset
    ) {
        return (data[offset] & 255)
                | ((data[offset + 1] & 255) << 8);
    }

    /**
     * Little-endian 24bit unsigned integer
     */
    private static int u24(
            byte[] data,
            int offset
    ) {
        return u16(data, offset)
                | ((data[offset + 2] & 255) << 16);
    }

    /**
     * Little-endian 32bit unsigned integer
     */
    private static long u32(
            byte[] data,
            int offset
    ) {
        return u24(data, offset)
                | ((long) (data[offset + 3] & 255) << 24);
    }
}
