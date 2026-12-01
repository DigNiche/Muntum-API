package com.digniche.muntum.program.repository;

import com.digniche.muntum.keyword.entity.Keyword;
import com.digniche.muntum.keyword.entity.KeywordType;
import com.digniche.muntum.keyword.entity.UserKeyword;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramKeyword;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.user.entity.User;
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
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.test.context.ActiveProfiles;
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
 * 취향 키워드 랜덤 카드의 조회 쿼리 3개 (키워드 순위, 후보 프로그램, 재확인)
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@Import(ProgramQueryRepositoryMostSelectedTasteCardsTest.TestAuditConfig.class)
class ProgramQueryRepositoryMostSelectedTasteCardsTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.45")
            .withCommand("--character-set-server=utf8mb4",
                    "--collation-server=utf8mb4_general_ci")
            .withEnv("TZ", "Asia/Seoul");

    @TestConfiguration
    @EnableJpaAuditing(auditorAwareRef = "testAuditorAware")
    static class TestAuditConfig {
        @Bean
        AuditorAware<UUID> testAuditorAware() {
            UUID auditor = UUID.randomUUID();
            return () -> Optional.of(auditor);
        }
    }

    private static final LocalDateTime BASE = LocalDateTime.of(2026, 11, 1, 12, 0);

    @Autowired
    ProgramQueryRepository programQueryRepository;

    @Autowired
    TestEntityManager em;

    @Test
    void 키워드_순위는_고른_사용자가_많은_순이고_같으면_먼저_등록된_순이다() {
        List<User> users = List.of(user("u1"), user("u2"), user("u3"));
        Keyword one = keyword("한 명", BASE);
        Keyword laterTie = keyword("두 명 나중", BASE.plusDays(2));
        Keyword earlierTie = keyword("두 명 먼저", BASE.plusDays(1));
        Keyword three = keyword("세 명", BASE.plusDays(3));
        select(one, users.get(0));
        select(laterTie, users.get(0), users.get(1));
        select(earlierTie, users.get(1), users.get(2));
        select(three, users.get(0), users.get(1), users.get(2));
        flushAndClear();

        List<TasteKeywordSelectionCount> ranking = programQueryRepository.findKeywordSelectionRanking();

        assertThat(ranking).extracting(TasteKeywordSelectionCount::name)
                .containsExactly("세 명", "두 명 먼저", "두 명 나중", "한 명");
        assertThat(ranking).extracting(TasteKeywordSelectionCount::selectedCount)
                .containsExactly(3L, 2L, 2L, 1L);
        assertThat(ranking.get(0).keywordId()).isEqualTo(three.getId());
    }

    @Test
    void 비활성_삭제_아무도_안_고른_키워드는_순위에_없다() {
        User user = user("u1");
        Keyword normal = keyword("정상", BASE);
        Keyword inactive = keyword("비활성", BASE);
        Keyword deleted = keyword("삭제", BASE);
        keyword("아무도 안 고름", BASE);
        inactive.deactivate();
        select(normal, user);
        select(inactive, user);
        select(deleted, user);
        em.flush();
        // active는 true인 채로 deletedAt 조건만 확인한다
        em.getEntityManager()
                .createQuery("UPDATE Keyword k SET k.deletedAt = :now WHERE k.id = :id")
                .setParameter("now", BASE)
                .setParameter("id", deleted.getId())
                .executeUpdate();
        em.clear();

        assertThat(programQueryRepository.findKeywordSelectionRanking())
                .extracting(TasteKeywordSelectionCount::name)
                .containsExactly("정상");
    }

    @Test
    void 후보는_운영_중이고_삭제되지_않은_프로그램만이며_종료일이_지나도_ACTIVE면_포함한다() {
        Keyword keyword = keyword("키워드", BASE);
        Keyword other = keyword("다른 키워드", BASE);
        Program active = program("운영 중", null, keyword);
        Program pastEndDate = program("종료일 지난 ACTIVE", LocalDate.of(2000, 1, 1), keyword);
        program("숨김", null, keyword).updateStatus(ProgramStatus.HIDDEN);
        program("종료", null, keyword).updateStatus(ProgramStatus.ENDED);
        program("삭제 상태", null, keyword).updateStatus(ProgramStatus.DELETED);
        program("삭제 표시", null, keyword).softDelete(UUID.randomUUID());
        program("요청하지 않은 키워드", null, other);
        flushAndClear();

        List<TasteKeywordProgram> candidates = programQueryRepository.findMostSelectedTasteCandidates(
                List.of(keyword.getId()), ProgramStatus.ACTIVE);

        assertThat(candidates).containsExactlyInAnyOrder(
                new TasteKeywordProgram(keyword.getId(), active.getId()),
                new TasteKeywordProgram(keyword.getId(), pastEndDate.getId()));
    }

    @Test
    void 삭제_표시된_연결은_후보에서_빠진다() {
        Keyword keyword = keyword("키워드", BASE);
        Program program = program("프로그램", null);
        ProgramKeyword link = em.persist(ProgramKeyword.builder().program(program).keyword(keyword).build());
        link.softDelete(UUID.randomUUID());
        flushAndClear();

        assertThat(programQueryRepository.findMostSelectedTasteCandidates(
                List.of(keyword.getId()), ProgramStatus.ACTIVE)).isEmpty();
    }

    @Test
    void 재확인은_운영_중이고_삭제되지_않은_프로그램만_돌려준다() {
        Program active = program("운영 중", null);
        Program hidden = program("숨김", null);
        hidden.updateStatus(ProgramStatus.HIDDEN);
        Program deleted = program("삭제", null);
        deleted.softDelete(UUID.randomUUID());
        flushAndClear();

        List<Program> alive = programQueryRepository.findAliveByIds(
                List.of(active.getId(), hidden.getId(), deleted.getId()), ProgramStatus.ACTIVE);

        assertThat(alive).extracting(Program::getId).containsExactly(active.getId());
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private User user(String name) {
        return em.persist(User.builder()
                .email(name + "@taste-cards.test")
                .password("password")
                .build());
    }

    // 등록 시각은 감사(Audit)가 현재 시각으로 채우므로, 순서를 고정하려고 저장 후 직접 바꾼다
    private Keyword keyword(String name, LocalDateTime createdAt) {
        Keyword keyword = em.persist(Keyword.builder().name(name).type(KeywordType.THEME).build());
        em.flush();
        em.getEntityManager()
                .createQuery("UPDATE Keyword k SET k.createdAt = :createdAt WHERE k.id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", keyword.getId())
                .executeUpdate();
        return keyword;
    }

    private void select(Keyword keyword, User... users) {
        for (User user : users) {
            em.persist(UserKeyword.builder().user(user).keyword(keyword).build());
        }
    }

    private Program program(String title, LocalDate endDate, Keyword... keywords) {
        Program program = em.persist(Program.builder()
                .title(title)
                .programType(ProgramType.EXHIBITION)
                .description(title + " 소개")
                .free(true)
                .venueName("테스트 장소")
                .address("서울시 테스트구")
                .latitude(new BigDecimal("37.5"))
                .longitude(new BigDecimal("127.0"))
                .endDate(endDate)
                .build());
        for (Keyword keyword : keywords) {
            em.persist(ProgramKeyword.builder().program(program).keyword(keyword).build());
        }
        return program;
    }
}
