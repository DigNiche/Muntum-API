package com.digniche.muntum.program.repository;

import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.scrap.entity.Scrap;
import com.digniche.muntum.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 스크랩 많은 순 프로그램 목록 (GET /api/v1/programs/hot)
 * - 운영 중·종료 프로그램 중 스크랩이 1개 이상 있는 것을 보여 준다
 * - 종료(status=ENDED) 프로그램은 맨 뒤. 종료일(endDate)은 보지 않는다
 * - 각 그룹 안은 스크랩이 많은 순 → 최신 등록순
 * - 실제 MySQL 컨테이너에 Flyway 마이그레이션을 적용한 뒤 저장소 쿼리를 실행
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@Import(ProgramQueryRepositoryMostScrappedTest.TestAuditConfig.class)
class ProgramQueryRepositoryMostScrappedTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.45")
            .withCommand("--character-set-server=utf8mb4",
                    "--collation-server=utf8mb4_general_ci")
            .withEnv("TZ", "Asia/Seoul");

    // created_by NOT NULL을 채우기 위한 테스트용 감사(Audit) 설정 (@DataJpaTest는 운영용 AuditConfig를 불러오지 않음)
    @TestConfiguration
    @EnableJpaAuditing(auditorAwareRef = "testAuditorAware")
    static class TestAuditConfig {
        @Bean
        AuditorAware<UUID> testAuditorAware() {
            UUID auditor = UUID.randomUUID();
            return () -> Optional.of(auditor);
        }
    }

    // 서비스가 넘기는 값과 같게
    private static final List<ProgramStatus> STATUSES = ProgramStatus.PUBLIC_VIEWABLE;
    private static final LocalDate TODAY = LocalDate.now();
    private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

    @Autowired
    ProgramQueryRepository programQueryRepository;

    @Autowired
    TestEntityManager em;

    private final List<User> users = new ArrayList<>();

    @BeforeEach
    void setUp() {
        users.clear();
        for (int i = 0; i < 3; i++) {
            users.add(em.persist(User.builder()
                    .email("user" + i + "@scrap-count.test")
                    .password("password")
                    .build()));
        }

        program("스크랩 3개", 1, 3);
        program("스크랩 2개 오래됨", 2, 2);
        program("스크랩 2개 최신", 3, 2);
        // 종료일은 지났지만 아직 ACTIVE (새벽 배치 전) → 앞 그룹
        program("종료일 지난 운영 중", 4, 1)
                .updateOperatingPeriod(List.of(TODAY.minusDays(10), TODAY.minusDays(1)));

        program("종료 스크랩 3개", 5, 3).updateStatus(ProgramStatus.ENDED);
        // 종료일이 남았지만 관리자가 ENDED로 바꾼 것 → 뒤 그룹
        Program earlyEnded = program("조기 종료 스크랩 1개", 6, 1);
        earlyEnded.updateOperatingPeriod(List.of(TODAY.minusDays(10), TODAY.plusDays(10)));
        earlyEnded.updateStatus(ProgramStatus.ENDED);
        program("종료 스크랩 1개 최신", 7, 1).updateStatus(ProgramStatus.ENDED);

        // 목록에서 빠져야 하는 프로그램
        program("스크랩 없음", 8, 0);
        program("종료 스크랩 없음", 9, 0).updateStatus(ProgramStatus.ENDED);
        program("숨김", 10, 3).updateStatus(ProgramStatus.HIDDEN);
        program("삭제됨", 11, 3).softDelete(UUID.randomUUID());

        em.flush();
        em.clear();
    }

    @Test
    void 종료_프로그램은_스크랩이_많아도_맨_뒤이고_그룹_안은_스크랩_많은_순_그다음_최신순이다() {
        Page<Program> page = hot(0, 20);

        assertThat(titles(page)).containsExactly(
                "스크랩 3개", "스크랩 2개 최신", "스크랩 2개 오래됨", "종료일 지난 운영 중",
                "종료 스크랩 3개", "종료 스크랩 1개 최신", "조기 종료 스크랩 1개");
        assertThat(page.getTotalElements()).isEqualTo(7);
    }

    @Test
    void 페이지를_나눠도_종료_그룹이_뒤에_이어지고_전체_개수는_같다() {
        Page<Program> first = hot(0, 3);
        Page<Program> second = hot(1, 3);
        Page<Program> third = hot(2, 3);

        assertThat(titles(first)).containsExactly("스크랩 3개", "스크랩 2개 최신", "스크랩 2개 오래됨");
        assertThat(titles(second)).containsExactly("종료일 지난 운영 중", "종료 스크랩 3개", "종료 스크랩 1개 최신");
        assertThat(titles(third)).containsExactly("조기 종료 스크랩 1개");
        assertThat(first.getTotalElements()).isEqualTo(7);
    }

    private Page<Program> hot(int page, int size) {
        return programQueryRepository.findProgramsOrderByScrapCount(
                STATUSES, ProgramStatus.ENDED, PageRequest.of(page, size));
    }

    private List<String> titles(Page<Program> page) {
        return page.getContent().stream().map(Program::getTitle).toList();
    }

    // 등록 시각은 감사(Audit)가 현재 시각으로 채우므로, 순서를 고정하려고 저장 후 직접 바꾼다
    private Program program(String title, int createdDay, int scrapCount) {
        Program program = em.persist(Program.builder()
                .title(title)
                .programType(ProgramType.EXHIBITION)
                .description(title + " 소개")
                .free(true)
                .venueName("테스트 장소")
                .address("서울시 테스트구")
                .latitude(new BigDecimal("37.5"))
                .longitude(new BigDecimal("127.0"))
                .build());
        for (int i = 0; i < scrapCount; i++) {
            em.persist(Scrap.builder().user(users.get(i)).program(program).build());
        }
        em.flush();
        em.getEntityManager()
                .createQuery("UPDATE Program p SET p.createdAt = :createdAt WHERE p.id = :id")
                .setParameter("createdAt", BASE.plusDays(createdDay))
                .setParameter("id", program.getId())
                .executeUpdate();
        return program;
    }
}
