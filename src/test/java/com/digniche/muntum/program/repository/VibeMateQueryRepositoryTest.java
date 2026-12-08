package com.digniche.muntum.program.repository;

import com.digniche.muntum.keyword.entity.Keyword;
import com.digniche.muntum.keyword.entity.KeywordType;
import com.digniche.muntum.keyword.entity.UserKeyword;
import com.digniche.muntum.keyword.repository.UserKeywordRepository;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommendationEmptyReason;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommendationResult;
import com.digniche.muntum.programreaction.entity.ProgramReaction;
import com.digniche.muntum.program.service.vibemate.LiveScrapStatsProvider;
import com.digniche.muntum.program.service.vibemate.ScrapStatsProvider;
import com.digniche.muntum.program.service.vibemate.ScrapStatsSnapshotHolder;
import com.digniche.muntum.program.service.vibemate.SnapshotScrapStatsProvider;
import com.digniche.muntum.program.service.vibemate.VibeMateRecommender;
import com.digniche.muntum.programreaction.entity.ReactionType;
import com.digniche.muntum.scrap.entity.Scrap;
import com.digniche.muntum.user.entity.User;
import com.digniche.muntum.user.entity.UserRole;
import com.digniche.muntum.user.entity.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

// 저장소 쿼리 R-1~R-14와 추천 전체 흐름 F-* (계획 문서 4.3). 스냅샷 빈은 갱신하지 않으므로 빈 추천기는 라이브로 센다
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@Import({VibeMateQueryRepositoryTest.TestAuditConfig.class, VibeMateRecommender.class, LiveScrapStatsProvider.class,
        ScrapStatsSnapshotHolder.class, SnapshotScrapStatsProvider.class})
class VibeMateQueryRepositoryTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.45")
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_general_ci")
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
    private static final List<ProgramStatus> ACTIVE_ENDED = List.of(ProgramStatus.ACTIVE, ProgramStatus.ENDED);
    private static final UserStatus ACTIVE_USER = UserStatus.ACTIVE;
    private static final UserRole MANAGER = UserRole.MANAGER;
    private static final ProgramStatus ACTIVE = ProgramStatus.ACTIVE;

    @Autowired VibeMateQueryRepository repository;
    @Autowired UserKeywordRepository userKeywordRepository;
    @Autowired TestEntityManager em;
    @Autowired VibeMateRecommender recommender;
    @Autowired ScrapStatsProvider scrapStatsProvider;
    @Autowired LiveScrapStatsProvider live;

    private final Map<String, Keyword> kw = new HashMap<>();
    private final Map<String, Program> p = new HashMap<>();
    private final Map<String, User> u = new HashMap<>();
    private int day = 0;

    @BeforeEach
    void setUp() {
        kw.clear(); p.clear(); u.clear(); day = 0;
        for (String name : List.of("사진", "차분", "몰입", "공예", "체험", "트렌디", "축제", "고요")) {
            kw.put(name, em.persist(Keyword.builder().name(name).type(KeywordType.THEME).build()));
        }
        for (String name : List.of("P1", "P2", "P3", "P4", "P5", "P6", "P7", "P8", "P9")) {
            p.put(name, program(name));
        }
        p.get("P5").updateStatus(ProgramStatus.HIDDEN);
        p.get("P8").updateStatus(ProgramStatus.ENDED);
        p.get("P9").softDelete(UUID.randomUUID());

        user("me", null, null, l("사진", "차분", "몰입", "고요"), l("P1"));
        user("A", null, null, l("사진", "차분", "공예"), l("P1", "P2", "P3", "P5", "P8"));
        user("B", null, null, l("사진", "몰입", "체험"), l("P2", "P4", "P7", "P8", "P9"));
        user("C", null, null, l("사진", "차분", "몰입", "트렌디"), l("P2", "P3", "P7", "P5", "P8", "P9"));
        user("D", null, null, l("사진", "트렌디", "체험"), l("P2", "P4", "P7"));
        user("E", null, null, l("트렌디", "체험", "공예"), l("P2", "P4"));
        user("F", null, null, l("트렌디", "체험", "축제"), l("P2", "P4", "P6"));
        user("G", null, null, l("사진", "축제", "공예"), l());
        user("H", UserRole.MANAGER, null, l("사진", "차분", "몰입"), l("P6"));
        user("I", null, UserStatus.SUSPENDED, l("사진", "차분", "공예"), l("P6"));
        user("J", null, null, l("사진", "고요", "축제"), l());
        user("K", null, null, l("사진", "고요"), l());
        kw.get("고요").deactivate();
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("R-1 키워드 취향 메이트")
    void r1() {
        List<UUID> mine = userKeywordRepository.findActiveKeywordIdsByUserId(id("me"));
        assertThat(mine).hasSize(3);
        assertThat(names(repository.findVibeMateIds(id("me"), mine, 2, ACTIVE_USER, MANAGER)))
                .containsExactlyInAnyOrder("A", "B", "C");
    }

    @Test
    @DisplayName("R-2 M")
    void r2() {
        assertThat(repository.countScrappersAmong(ids("A", "B", "C"), ACTIVE)).isEqualTo(3);
    }

    @Test
    @DisplayName("R-3·R-6·R-7 m_p, o_p, o_p >= m_p")
    void r3r6r7() {
        List<VibeMateProgramScrapCount> m = repository.countScrapsByProgramAmong(ids("A", "B", "C"), ACTIVE, 2);
        Map<String, Long> mByName = m.stream().collect(Collectors.toMap(c -> pname(c.programId()), VibeMateProgramScrapCount::vibemateCount));
        assertThat(mByName).isEqualTo(Map.of("P2", 3L, "P3", 2L, "P7", 2L));
        assertThat(m).allSatisfy(c -> assertThat(c.createdAt()).isNotNull());

        List<ProgramScrapCount> o = repository.countEligibleScrapsByProgram(pids("P2", "P3", "P7"), id("me"), ACTIVE_USER, MANAGER);
        Map<String, Long> oByName = o.stream().collect(Collectors.toMap(c -> pname(c.programId()), ProgramScrapCount::scrapCount));
        assertThat(oByName).isEqualTo(Map.of("P2", 6L, "P3", 2L, "P7", 3L));
        mByName.forEach((k, v) -> assertThat(oByName.get(k)).isGreaterThanOrEqualTo(v));
    }

    @Test
    @DisplayName("R-4 내 스크랩 전체")
    void r4() {
        scrap("me", "P5");
        em.flush();
        em.clear();
        assertThat(pnames(repository.findMyScrappedProgramIds(id("me")))).containsExactlyInAnyOrder("P1", "P5");
    }

    @Test
    @DisplayName("R-5 O 라이브")
    void r5() {
        assertThat(repository.countEligibleScrappersExcluding(id("me"), ACTIVE_USER, MANAGER, ACTIVE)).isEqualTo(6);
    }

    @Test
    @DisplayName("R-8 카드용 프로그램")
    void r8() {
        List<Program> found = repository.findProgramsByIdsAndStatus(pids("P3", "P5", "P9"), ACTIVE);
        assertThat(found).extracting(Program::getTitle).containsExactly("P3");
    }

    @Test
    @DisplayName("R-9 보관함 취향 메이트")
    void r9() {
        assertThat(names(repository.findCoScrapVibeMateIds(id("B"), ACTIVE_ENDED, 2, ACTIVE_USER, MANAGER)))
                .containsExactlyInAnyOrder("A", "C", "D", "E", "F");
        assertThat(names(repository.findCoScrapVibeMateIds(id("B"), List.of(ProgramStatus.ACTIVE), 2, ACTIVE_USER, MANAGER)))
                .containsExactlyInAnyOrder("C", "D", "E", "F");
    }

    @Test
    @DisplayName("R-10 내 싫어요")
    void r10() {
        react("me", "P3", ReactionType.DISLIKE);
        react("me", "P7", ReactionType.LIKE);
        react("A", "P2", ReactionType.DISLIKE);
        em.flush();
        em.clear();
        assertThat(pnames(repository.findMyReactedProgramIds(id("me"), ReactionType.DISLIKE))).containsExactly("P3");
    }

    @Test
    @DisplayName("R-11 스냅샷 O_all, o_p_all")
    void r11() {
        assertThat(repository.countAllEligibleScrappers(ACTIVE_USER, MANAGER, ACTIVE)).isEqualTo(7);
        Map<String, Long> all = repository.countAllEligibleScrapsByProgram(ACTIVE_USER, MANAGER, ACTIVE).stream()
                .collect(Collectors.toMap(c -> pname(c.programId()), ProgramScrapCount::scrapCount));
        assertThat(all).isEqualTo(Map.of("P1", 2L, "P2", 6L, "P3", 2L, "P4", 4L, "P6", 1L, "P7", 3L));
    }

    @Test
    @DisplayName("R-12 나의 집계 대상 스크랩 수")
    void r12() {
        assertThat(repository.countMyEligibleScraps(id("me"), ACTIVE_USER, MANAGER, ACTIVE)).isEqualTo(1);
        assertThat(repository.countMyEligibleScraps(id("B"), ACTIVE_USER, MANAGER, ACTIVE)).isEqualTo(3);
        assertThat(repository.countMyEligibleScraps(id("G"), ACTIVE_USER, MANAGER, ACTIVE)).isEqualTo(0);
        assertThat(repository.countMyEligibleScraps(id("H"), ACTIVE_USER, MANAGER, ACTIVE)).isEqualTo(0);
        assertThat(repository.countMyEligibleScraps(id("I"), ACTIVE_USER, MANAGER, ACTIVE)).isEqualTo(0);
    }


    @Test
    @DisplayName("R-13 스냅샷 제공자와 라이브 제공자의 값이 같다")
    void r13() {
        ScrapStatsSnapshotHolder holder = new ScrapStatsSnapshotHolder(repository);
        holder.refresh();
        SnapshotScrapStatsProvider snapshot = new SnapshotScrapStatsProvider(holder, live, repository);
        List<UUID> operating = pids("P1", "P2", "P3", "P4", "P6", "P7");
        for (String user : l("me", "A", "B", "G", "H", "I")) {
            assertThat(snapshot.everyoneWithScrap(id(user))).as(user + " O").isEqualTo(live.everyoneWithScrap(id(user)));
            List<UUID> mine = repository.findMyScrappedProgramIds(id(user));
            List<UUID> notMine = operating.stream().filter(pid -> !mine.contains(pid)).toList();
            assertThat(byPname(snapshot.everyoneScrapCounts(id(user), notMine))).as(user + " o_p")
                    .isEqualTo(byPname(live.everyoneScrapCounts(id(user), notMine)));
        }
        assertThat(snapshot.everyoneWithScrap(id("me"))).isEqualTo(6);
        assertThat(snapshot.everyoneWithScrap(id("H"))).isEqualTo(7);
    }

    @Test
    @DisplayName("R-14 @Primary 제공자는 스냅샷 제공자")
    void r14() {
        assertThat(scrapStatsProvider).isInstanceOf(SnapshotScrapStatsProvider.class);
    }

    // ---- 단계 3: 전체 흐름 (라이브 경로) ----
    private void flushAndClear() { em.flush(); em.clear(); }
    private void assertResult(String user, List<String> expected, VibeMateRecommendationEmptyReason reason) {
        VibeMateRecommendationResult r = recommender.recommend(id(user));
        assertThat(pnames(r.programIds())).containsExactlyElementsOf(expected);
        assertThat(r.emptyReason()).isEqualTo(reason);
    }

    @Test @DisplayName("F-1 기본 데이터") void f1() { assertResult("me", l("P3", "P7"), null); }

    @Test @DisplayName("F-2 내 스크랩 P3 제외 → 1개만 남으면 빈 결과") void f2() {
        scrap("me", "P3"); flushAndClear();
        assertResult("me", l(), VibeMateRecommendationEmptyReason.NO_CANDIDATES);
    }

    @Test @DisplayName("F-3 C 스크랩 삭제 → 취향 메이트 부족") void f3() {
        em.getEntityManager().createQuery("DELETE FROM Scrap s WHERE s.user.id = :id").setParameter("id", id("C")).executeUpdate();
        flushAndClear();
        assertResult("me", l(), VibeMateRecommendationEmptyReason.NOT_ENOUGH_VIBEMATE);
    }

    @Test @DisplayName("F-4 켜진 키워드 1개") void f4() { assertResult("K", l(), VibeMateRecommendationEmptyReason.NOT_ENOUGH_TASTE_KEYWORDS); }

    @Test @DisplayName("F-6 2단계 예시") void f6() {
        stage2Data("P8");
        assertResult("me", l("P3", "P7", "P10"), null);
    }

    @Test @DisplayName("F-7 숨김 스크랩은 보관함 취향 메이트를 만들지 않는다") void f7() {
        stage2Data("P5");
        assertResult("me", l("P3", "P7"), null);
    }

    @Test @DisplayName("F-8 싫어요 제외 → 1개만 남으면 빈 결과") void f8() {
        react("me", "P3", ReactionType.DISLIKE);
        react("me", "P7", ReactionType.LIKE);
        flushAndClear();
        assertResult("me", l(), VibeMateRecommendationEmptyReason.NO_CANDIDATES);
    }

    @Test @DisplayName("F-9 2단계에서도 싫어요 제외") void f9() {
        stage2Data("P8");
        react("me", "P10", ReactionType.DISLIKE);
        flushAndClear();
        assertResult("me", l("P3", "P7"), null);
    }

    @Test @DisplayName("F-10 남은 후보 없음") void f10() {
        scrap("me", "P3"); scrap("me", "P7"); flushAndClear();
        assertResult("me", l(), VibeMateRecommendationEmptyReason.NO_CANDIDATES);
    }

    // ---- 단계 3-2: 스냅샷 경로가 라이브와 같은 결과를 낸다 ----
    private VibeMateRecommender liveRecommender() {
        return new VibeMateRecommender(userKeywordRepository, repository, live);
    }

    private VibeMateRecommender snapshotRecommender(ScrapStatsSnapshotHolder holder) {
        return new VibeMateRecommender(userKeywordRepository, repository, new SnapshotScrapStatsProvider(holder, live, repository));
    }

    private void assertSameAsLive(VibeMateRecommender snapshotRecommender, String... users) {
        VibeMateRecommender liveRecommender = liveRecommender();
        for (String user : users) {
            VibeMateRecommendationResult expected = liveRecommender.recommend(id(user));
            VibeMateRecommendationResult actual = snapshotRecommender.recommend(id(user));
            assertThat(pnames(actual.programIds())).as(user).isEqualTo(pnames(expected.programIds()));
            assertThat(actual.emptyReason()).as(user).isEqualTo(expected.emptyReason());
        }
    }

    @Test @DisplayName("F-11 스냅샷 추천기와 라이브 추천기의 결과가 같다") void f11() {
        ScrapStatsSnapshotHolder holder = new ScrapStatsSnapshotHolder(repository);
        holder.refresh();
        VibeMateRecommender snapshotRecommender = snapshotRecommender(holder);
        assertThat(pnames(snapshotRecommender.recommend(id("me")).programIds())).containsExactly("P3", "P7");
        assertSameAsLive(snapshotRecommender, "me", "A", "B", "C", "D", "E", "F", "G", "J", "K");

        stage2Data("P8");
        holder.refresh();
        assertThat(pnames(snapshotRecommender.recommend(id("me")).programIds())).containsExactly("P3", "P7", "P10");
        assertSameAsLive(snapshotRecommender, "me", "A", "B", "C", "D", "E", "F", "G", "J", "K");
    }

    @Test @DisplayName("F-12 스냅샷 뒤에 바뀐 데이터도 보정·부분 라이브로 라이브와 같은 결과") void f12() {
        ScrapStatsSnapshotHolder holder = new ScrapStatsSnapshotHolder(repository);
        holder.refresh();
        p.put("P10", program("P10"));
        scrap("B", "P3");
        scrap("A", "P10");
        scrap("B", "P10");
        flushAndClear();
        VibeMateRecommender snapshotRecommender = snapshotRecommender(holder);
        assertThat(pnames(snapshotRecommender.recommend(id("me")).programIds())).containsExactly("P3", "P10", "P7");
        assertThat(pnames(liveRecommender().recommend(id("me")).programIds())).containsExactly("P3", "P10", "P7");
    }

    // ---- 데이터 만들기 도우미 ----
    private Program program(String title) {
        Program program = em.persist(Program.builder()
                .title(title).programType(ProgramType.EXHIBITION).description(title + " 소개").free(true)
                .venueName("테스트 장소").address("서울시 테스트구")
                .latitude(new BigDecimal("37.5")).longitude(new BigDecimal("127.0")).build());
        em.flush();
        em.getEntityManager().createQuery("UPDATE Program p SET p.createdAt = :c WHERE p.id = :id")
                .setParameter("c", BASE.plusDays(day++)).setParameter("id", program.getId()).executeUpdate();
        return program;
    }

    // role이 null이면 User 빌더가 AUDIENCE로 채운다
    private void user(String name, UserRole role, UserStatus status, List<String> keywords, List<String> scraps) {
        User user = em.persist(User.builder().email(name.toLowerCase() + "@vibemate.test").password("pw").role(role).build());
        if (status != null) user.updateStatus(status);
        keywords.forEach(k -> em.persist(UserKeyword.builder().user(user).keyword(kw.get(k)).build()));
        scraps.forEach(s -> em.persist(Scrap.builder().user(user).program(p.get(s)).build()));
        u.put(name, user);
    }

    // 테스트 안에서 데이터를 더할 때 (em.clear() 뒤라 em.find로 다시 읽는다)
    private void scrap(String user, String program) {
        em.persist(Scrap.builder().user(em.find(User.class, id(user))).program(em.find(Program.class, pid(program))).build());
    }

    private void react(String user, String program, ReactionType type) {
        em.persist(ProgramReaction.builder().user(em.find(User.class, id(user)))
                .program(em.find(Program.class, pid(program))).reactionType(type).build());
    }

    /** 2.5의 2단계 예시와 같은 데이터: me가 extraMine도 담고, D가 P1·extraMine을 담고, 새 운영 중 프로그램 P10(11/10)을 A·D가 담는다 */
    private void stage2Data(String extraMine) {
        p.put("P10", program("P10"));
        scrap("me", extraMine);
        scrap("D", "P1");
        scrap("D", extraMine);
        scrap("A", "P10");
        scrap("D", "P10");
        em.flush();
        em.clear();
    }
    // ---- 짧은 도우미 ----
    private static List<String> l(String... s) { return Arrays.asList(s); }
    private UUID id(String name) { return u.get(name).getId(); }
    private UUID pid(String name) { return p.get(name).getId(); }
    private List<UUID> ids(String... names) { return Arrays.stream(names).map(this::id).toList(); }
    private List<UUID> pids(String... names) { return Arrays.stream(names).map(this::pid).toList(); }
    private String name(UUID id) { return u.entrySet().stream().filter(e -> e.getValue().getId().equals(id)).findFirst().orElseThrow().getKey(); }
    private String pname(UUID id) { return p.entrySet().stream().filter(e -> e.getValue().getId().equals(id)).findFirst().orElseThrow().getKey(); }
    private List<String> names(List<UUID> ids) { return ids.stream().map(this::name).toList(); }
    private List<String> pnames(List<UUID> ids) { return ids.stream().map(this::pname).toList(); }
    private Map<String, Long> byPname(Map<UUID, Long> counts) {
        return counts.entrySet().stream().collect(Collectors.toMap(e -> pname(e.getKey()), Map.Entry::getValue));
    }
}
