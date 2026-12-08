package com.digniche.muntum.editorpick.repository;

import com.digniche.muntum.editorpick.entity.EditorPick;
import com.digniche.muntum.editorpick.service.EditorPickImageService;
import com.digniche.muntum.global.storage.ImageStorageService;
import com.digniche.muntum.editorpick.entity.EditorPickProgram;
import com.digniche.muntum.global.config.AuditConfig;
import com.digniche.muntum.global.config.AuditorAwareImpl;
import com.digniche.muntum.global.security.UserPrincipal;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDateTime;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/muntum_editorpick_test",
        "spring.datasource.username=muntum_test",
        "spring.datasource.password=${EDITOR_PICK_TEST_DB_PASSWORD}",
        "spring.flyway.url=jdbc:mysql://127.0.0.1:3306/muntum_editorpick_test",
        "spring.flyway.user=muntum_test",
        "spring.flyway.password=${EDITOR_PICK_TEST_DB_PASSWORD}",
        "spring.flyway.schemas=muntum_editorpick_test",
        "spring.flyway.default-schema=muntum_editorpick_test",
        "spring.flyway.clean-disabled=true",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("editorpick-test")
@Import({AuditConfig.class, AuditorAwareImpl.class})
@EnabledIfEnvironmentVariable(named = "EDITOR_PICK_MYSQL_TEST", matches = "true")
class EditorPickRepositoryTest {
    private static final UUID MANAGER = UUID.randomUUID();
    @Autowired EditorPickRepository picks;
    @Autowired EditorPickProgramRepository links;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;

    @Test
    void publicFilterAndOrderAreEnforcedByJpaQuery() {
        EditorPick pick = savePick();
        Program a = saveProgram("A", ProgramStatus.ACTIVE, false);
        Program b = saveProgram("B", ProgramStatus.HIDDEN, false);
        Program c = saveProgram("C", ProgramStatus.ENDED, false);
        Program d = saveProgram("D", ProgramStatus.DELETED, false);
        Program e = saveProgram("E", ProgramStatus.ACTIVE, true);
        links.saveAllAndFlush(List.of(link(pick,a,1),link(pick,b,2),link(pick,c,3),link(pick,d,4),link(pick,e,5)));
        UUID id = pick.getId();
        em.clear();
        assertEquals(List.of(a.getId(), c.getId()), publicIds(id));
        assertEquals(5, links.findAllByEditorPickId(id).size());
        assertEquals(5L, links.countByEditorPickIds(List.of(id)).get(0).getProgramCount());
    }

    @Test
    void deletedPickIsExcludedFromPublicAndManagerQueries() {
        EditorPick pick = savePick();
        Program program = saveProgram("A", ProgramStatus.ACTIVE, false);
        links.saveAndFlush(link(pick, program, 1));
        pick.softDelete(MANAGER);
        em.flush();
        UUID id = pick.getId();
        em.clear();
        assertTrue(picks.findByIdAndDeletedAtIsNull(id).isEmpty());
        assertTrue(picks.findByIdForUpdate(id).isEmpty());
        assertTrue(picks.findByDeletedAtIsNullAndTitleContaining(pick.getTitle(), PageRequest.of(0, 20)).isEmpty());
        assertTrue(publicIds(id).isEmpty());
        assertEquals(1, links.findAllByEditorPickId(id).size());
    }

    @Test
    void duplicateProgramViolatesDatabaseUniqueConstraint() {
        EditorPick pick = savePick();
        Program a = saveProgram("A", ProgramStatus.ACTIVE, false);
        links.saveAndFlush(link(pick, a, 1));
        assertThrows(DataIntegrityViolationException.class, () -> links.saveAndFlush(link(pick, a, 2)));
    }

    @Test
    void duplicateOrderViolatesDatabaseUniqueConstraint() {
        EditorPick pick = savePick();
        Program a = saveProgram("A", ProgramStatus.ACTIVE, false);
        Program b = saveProgram("B", ProgramStatus.ACTIVE, false);
        links.saveAndFlush(link(pick, a, 1));
        assertThrows(DataIntegrityViolationException.class, () -> links.saveAndFlush(link(pick, b, 1)));
    }

    @Test
    void databaseCheckConstraintRejectsOutOfRangeOrder() {
        EditorPick pick = savePick();
        Program a = saveProgram("A", ProgramStatus.ACTIVE, false);
        assertThrows(DataIntegrityViolationException.class, () -> insertRawLink(pick.getId(), a.getId(), 6));
    }

    @Test
    void databaseForeignKeyRejectsMissingProgram() {
        EditorPick pick = savePick();
        assertThrows(DataIntegrityViolationException.class, () -> insertRawLink(pick.getId(), UUID.randomUUID(), 1));
    }

    private void insertRawLink(UUID pickId, UUID programId, int order) {
        jdbc.update("""
                INSERT INTO editor_pick_programs (id, editor_pick_id, program_id, display_order)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?)
                """, UUID.randomUUID().toString(), pickId.toString(), programId.toString(), order);
    }

    @Test
    void auditReplacementIncludesSoftDeletedContentAndPreservesDates() {
        var oldContext = SecurityContextHolder.getContext();
        var principal = new UserPrincipal(MANAGER, "MANAGER");
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
        try {
            EditorPick pick = savePick();
            pick.softDelete(MANAGER);
            em.flush();
            UUID id = pick.getId();
            em.clear();
            EditorPick before = picks.findById(id).orElseThrow();
            LocalDateTime createdAt = before.getCreatedAt();
            LocalDateTime updatedAt = before.getUpdatedAt();
            UUID withdrawn = AuditorAwareImpl.toWithdrawnUserUuid("MANAGER", MANAGER);
            picks.replaceCreatedByWith(MANAGER, withdrawn);
            picks.replaceUpdatedByWith(MANAGER, withdrawn);
            picks.replaceDeletedByWith(MANAGER, withdrawn);
            em.clear();
            EditorPick after = picks.findById(id).orElseThrow();
            assertEquals(withdrawn, after.getCreatedBy());
            assertEquals(withdrawn, after.getUpdatedBy());
            assertEquals(withdrawn, after.getDeletedBy());
            assertEquals(createdAt, after.getCreatedAt());
            assertEquals(updatedAt, after.getUpdatedAt());
            assertNotNull(after.getDeletedAt());
        } finally {
            SecurityContextHolder.setContext(oldContext);
        }
    }

    @Test
    void bulkAuditUpdateReloadsChangedValues() {
        EditorPick pick = savePick();
        UUID id = pick.getId();
        LocalDateTime time = LocalDateTime.of(2026, 11, 28, 12, 0);
        assertEquals(1, picks.updateModifiedAudit(id, time, MANAGER));
        EditorPick fresh = picks.findByIdAndDeletedAtIsNull(id).orElseThrow();
        assertEquals(time, fresh.getUpdatedAt());
        assertEquals(MANAGER, fresh.getUpdatedBy());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void replacementRollsBackWhenLaterStepFails() {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        Fixture f = tx.execute(status -> fixture());
        try {
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
                EditorPick pick = picks.findByIdForUpdate(f.pickId()).orElseThrow();
                Program b = em.find(Program.class, f.bId());
                links.deleteAllByEditorPickId(f.pickId());
                links.saveAndFlush(link(pick, b, 1));
                throw new IllegalStateException("injected failure after flush");
            }));
            assertEquals(List.of(f.aId()), tx.execute(status -> publicIds(f.pickId())));
        } finally {
            cleanup(tx, f);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void realTransactionCompletionCleansCorrectImage() throws IOException {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        ImageStorageService storage = mock(ImageStorageService.class);
        EditorPickImageService imageService = new EditorPickImageService(storage);
        String oldUrl = "https://example.test/cover.png";
        String newUrl = "https://example.test/new.png";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", out);
        var prepared = imageService.prepareRequiredImage(new MockMultipartFile("image", "test.png", "image/png", out.toByteArray()));
        when(storage.upload(any(MultipartFile.class), eq("editor-pick"))).thenReturn(newUrl);
        Fixture f = tx.execute(status -> fixture());
        try {
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
                EditorPick pick = picks.findByIdForUpdate(f.pickId()).orElseThrow();
                String url = imageService.uploadForChange(prepared, pick.getImageUrl());
                pick.update(pick.getTitle(), pick.getDescription(), url);
                em.flush();
                throw new IllegalStateException("injected failure after flush");
            }));
            verify(storage).delete(newUrl);
            verify(storage, never()).delete(oldUrl);
            assertEquals(oldUrl, tx.execute(status -> picks.findById(f.pickId()).orElseThrow().getImageUrl()));

            tx.executeWithoutResult(status -> {
                EditorPick pick = picks.findByIdForUpdate(f.pickId()).orElseThrow();
                String url = imageService.uploadForChange(prepared, pick.getImageUrl());
                pick.update(pick.getTitle(), pick.getDescription(), url);
                verify(storage, never()).delete(oldUrl);
            });
            verify(storage).delete(oldUrl);
            verify(storage, times(1)).delete(newUrl);
            assertEquals(newUrl, tx.execute(status -> picks.findById(f.pickId()).orElseThrow().getImageUrl()));
        } finally {
            cleanup(tx, f);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentUpdateAndDeleteAreSerializedByParentLock() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        Fixture f = tx.execute(status -> fixture());
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> tx.executeWithoutResult(status -> {
                EditorPick pick = picks.findByIdForUpdate(f.pickId()).orElseThrow();
                locked.countDown();
                await(release);
                pick.softDelete(MANAGER);
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            Future<Boolean> second = executor.submit(() -> tx.execute(status -> {
                secondStarted.countDown();
                return picks.findByIdForUpdate(f.pickId()).isEmpty();
            }));
            assertTrue(secondStarted.await(10, TimeUnit.SECONDS));
            // 짧은 대기 확인: 실제 커밋 후 결과 검증과 함께 사용한다.
            assertThrows(TimeoutException.class, () -> second.get(250, TimeUnit.MILLISECONDS));
            release.countDown();
            first.get(10, TimeUnit.SECONDS);
            assertTrue(second.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdown();
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                executor.shutdownNow();
                throw new IllegalStateException("worker still running; inspect dedicated test DB before cleanup");
            }
            cleanup(tx, f);
        }
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("latch timeout");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private List<UUID> publicIds(UUID id) {
        return links.findPublicByEditorPickId(id, ProgramStatus.PUBLIC_VIEWABLE).stream()
                .map(l -> l.getProgram().getId()).toList();
    }

    private EditorPick savePick() {
        return picks.saveAndFlush(EditorPick.builder().title("test-" + UUID.randomUUID())
                .description("테스트 설명").imageUrl("https://example.test/cover.png").build());
    }

    private Program saveProgram(String title, ProgramStatus status, boolean deleted) {
        Program program = Program.builder().title("test-" + title + UUID.randomUUID())
                .programType(ProgramType.EXHIBITION).description("설명").free(true)
                .venueName("테스트 장소").address("테스트 주소").build();
        program.updateStatus(status);
        if (deleted) program.softDelete(MANAGER);
        em.persist(program);
        em.flush();
        return program;
    }

    private EditorPickProgram link(EditorPick pick, Program program, int order) {
        return new EditorPickProgram(pick, program, order);
    }

    private Fixture fixture() {
        EditorPick pick = savePick();
        Program a = saveProgram("A", ProgramStatus.ACTIVE, false);
        Program b = saveProgram("B", ProgramStatus.ACTIVE, false);
        links.saveAndFlush(link(pick, a, 1));
        return new Fixture(pick.getId(), a.getId(), b.getId());
    }

    private void cleanup(TransactionTemplate tx, Fixture f) {
        tx.executeWithoutResult(status -> {
            links.deleteAllByEditorPickId(f.pickId());
            picks.deleteById(f.pickId());
            picks.flush();
            em.remove(em.find(Program.class, f.aId()));
            em.remove(em.find(Program.class, f.bId()));
            em.flush();
        });
    }

    private record Fixture(UUID pickId, UUID aId, UUID bId) {}
}
