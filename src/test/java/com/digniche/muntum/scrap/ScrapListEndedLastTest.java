package com.digniche.muntum.scrap;

import com.digniche.muntum.global.PageResponse;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.program.service.ProgramImageService;
import com.digniche.muntum.scrap.dto.request.ScrapSortType;
import com.digniche.muntum.scrap.entity.Scrap;
import com.digniche.muntum.scrap.service.ScrapService;
import com.digniche.muntum.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 내 스크랩 목록 (GET /api/v1/scraps/me)
 * - 종료(status=ENDED) 프로그램은 어떤 정렬 기준·방향을 골라도 목록 맨 뒤. 종료일(endDate)은 보지 않는다
 * - 종료 그룹과 진행 중 그룹 안의 순서는 고른 정렬 기준을 따른다
 * - 실제 MySQL 컨테이너에 Flyway 마이그레이션을 적용한 뒤 서비스를 실행
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@Import({ScrapService.class, ScrapListEndedLastTest.TestAuditConfig.class})
class ScrapListEndedLastTest {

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

    private static final LocalDate TODAY = LocalDate.now();
    private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

    @Autowired
    ScrapService scrapService;

    @Autowired
    TestEntityManager em;

    @MockitoBean
    ProgramImageService programImageService;

    private User me;

    @BeforeEach
    void setUp() {
        me = user("me@scrap-list.test");
        User other = user("other@scrap-list.test");

        // 숫자는 (스크랩한 날, 프로그램 등록한 날)이 BASE에서 며칠 뒤인지 (클수록 최근)
        scrapped(me, "진행1", 1, 3, TODAY.plusDays(20));
        // 종료일은 지났지만 아직 ACTIVE (새벽 배치 전) → 앞 그룹
        scrapped(me, "진행2 종료일 지남", 3, 1, TODAY.minusDays(1));
        scrapped(me, "진행3", 5, 2, TODAY.plusDays(20));
        scrapped(me, "종료1", 6, 6, TODAY.minusDays(5)).updateStatus(ProgramStatus.ENDED);
        // 종료일이 남았지만 관리자가 ENDED로 바꾼 것 → 뒤 그룹
        scrapped(me, "종료2 조기 종료", 2, 5, TODAY.plusDays(30)).updateStatus(ProgramStatus.ENDED);

        // 목록에서 빠져야 하는 것
        scrapped(me, "숨김", 7, 7, TODAY.plusDays(20)).updateStatus(ProgramStatus.HIDDEN);
        scrapped(me, "삭제됨", 8, 8, TODAY.plusDays(20)).softDelete(UUID.randomUUID());
        scrapped(other, "남의 스크랩", 9, 9, TODAY.plusDays(20));

        em.flush();
        em.clear();
    }

    @ParameterizedTest
    @EnumSource(ScrapSortType.class)
    void 어떤_정렬_기준과_방향을_골라도_종료_프로그램은_맨_뒤에_있다(ScrapSortType sort) {
        for (Sort.Direction order : Sort.Direction.values()) {
            PageResponse<ProgramCardResponse> page = myScraps(sort, order, 0, 20);

            assertThat(page.content()).as("%s %s", sort, order)
                    .extracting(ProgramCardResponse::status)
                    .containsExactly(
                            ProgramStatus.ACTIVE, ProgramStatus.ACTIVE, ProgramStatus.ACTIVE,
                            ProgramStatus.ENDED, ProgramStatus.ENDED);
        }
    }

    @Test
    void 스크랩순은_오름차순으로_바꿔도_그룹_순서는_그대로이고_그룹_안만_뒤집힌다() {
        assertThat(titles(myScraps(ScrapSortType.SCRAPPED_AT, Sort.Direction.DESC, 0, 20)))
                .containsExactly("진행3", "진행2 종료일 지남", "진행1", "종료1", "종료2 조기 종료");
        assertThat(titles(myScraps(ScrapSortType.SCRAPPED_AT, Sort.Direction.ASC, 0, 20)))
                .containsExactly("진행1", "진행2 종료일 지남", "진행3", "종료2 조기 종료", "종료1");
    }

    @Test
    void 프로그램_등록일순은_그룹_안에서_등록일을_따른다() {
        assertThat(titles(myScraps(ScrapSortType.LATEST, Sort.Direction.DESC, 0, 20)))
                .containsExactly("진행1", "진행3", "진행2 종료일 지남", "종료1", "종료2 조기 종료");
    }

    @Test
    void 종료일순에서_종료일이_같으면_최근에_스크랩한_것이_먼저다() {
        assertThat(titles(myScraps(ScrapSortType.END_DATE, Sort.Direction.ASC, 0, 20)))
                .containsExactly("진행2 종료일 지남", "진행3", "진행1", "종료1", "종료2 조기 종료");
    }

    @Test
    void 페이지를_나눠도_종료_그룹은_뒤_페이지에_이어지고_전체_개수는_같다() {
        PageResponse<ProgramCardResponse> first = myScraps(ScrapSortType.SCRAPPED_AT, Sort.Direction.DESC, 0, 2);
        PageResponse<ProgramCardResponse> second = myScraps(ScrapSortType.SCRAPPED_AT, Sort.Direction.DESC, 1, 2);
        PageResponse<ProgramCardResponse> third = myScraps(ScrapSortType.SCRAPPED_AT, Sort.Direction.DESC, 2, 2);

        assertThat(titles(first)).containsExactly("진행3", "진행2 종료일 지남");
        assertThat(titles(second)).containsExactly("진행1", "종료1");
        assertThat(titles(third)).containsExactly("종료2 조기 종료");
        assertThat(first.totalElements()).isEqualTo(5);
    }

    private PageResponse<ProgramCardResponse> myScraps(
            ScrapSortType sort, Sort.Direction order, int page, int size) {
        return scrapService.getMyScraps(me.getId(), sort, order, page, size);
    }

    private List<String> titles(PageResponse<ProgramCardResponse> page) {
        return page.content().stream().map(ProgramCardResponse::title).toList();
    }

    private User user(String email) {
        return em.persist(User.builder().email(email).password("password").build());
    }

    // 등록·스크랩 시각은 감사(Audit)가 현재 시각으로 채우므로, 순서를 고정하려고 저장 후 직접 바꾼다
    private Program scrapped(User user, String title, int scrappedDay, int createdDay, LocalDate endDate) {
        Program program = em.persist(Program.builder()
                .title(title)
                .programType(ProgramType.EXHIBITION)
                .description(title + " 소개")
                .free(true)
                .startDate(TODAY.minusDays(30))
                .endDate(endDate)
                .venueName("테스트 장소")
                .address("서울시 테스트구")
                .latitude(new BigDecimal("37.5"))
                .longitude(new BigDecimal("127.0"))
                .build());
        Scrap scrap = em.persist(Scrap.builder().user(user).program(program).build());
        em.flush();
        em.getEntityManager()
                .createQuery("UPDATE Program p SET p.createdAt = :createdAt WHERE p.id = :id")
                .setParameter("createdAt", BASE.plusDays(createdDay))
                .setParameter("id", program.getId())
                .executeUpdate();
        em.getEntityManager()
                .createQuery("UPDATE Scrap s SET s.createdAt = :createdAt WHERE s.id = :id")
                .setParameter("createdAt", BASE.plusDays(scrappedDay))
                .setParameter("id", scrap.getId())
                .executeUpdate();
        return program;
    }
}
