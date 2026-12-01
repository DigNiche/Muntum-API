package com.digniche.muntum.program.dto.response;

import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.program.entity.ReservationType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 키워드 목록이 없는 프로그램 카드
 * - ProgramCardResponse에서 keywords만 뺀 것. 연관 데이터를 읽지 않아 트랜잭션 밖에서 만들 수 있다
 */
public record TasteKeywordProgramCardResponse(
        UUID id,
        String title,
        ProgramType programType,
        String tagline,
        ReservationType reservationType,
        boolean free,
        String price,
        String venueName,
        String address,
        BigDecimal latitude,
        BigDecimal longitude,
        LocalDate startDate,
        LocalDate endDate,
        ProgramStatus status,
        String thumbnailUrl,
        boolean ended,
        boolean isNew
) {
    public static TasteKeywordProgramCardResponse from(Program program, String thumbnailUrl) {
        boolean ended = program.getEndDate() != null
                && program.getEndDate().isBefore(LocalDate.now());
        boolean isNew = program.getCreatedAt() != null
                && !program.getCreatedAt()
                .isBefore(LocalDateTime.now().minusWeeks(2));
        return new TasteKeywordProgramCardResponse(
                program.getId(),
                program.getTitle(),
                program.getProgramType(),
                program.getTagline(),
                program.getReservationType(),
                program.isFree(),
                program.getPrice(),
                program.getVenueName(),
                program.getAddress(),
                program.getLatitude(),
                program.getLongitude(),
                program.getStartDate(),
                program.getEndDate(),
                program.getStatus(),
                thumbnailUrl,
                ended,
                isNew
        );
    }
}
