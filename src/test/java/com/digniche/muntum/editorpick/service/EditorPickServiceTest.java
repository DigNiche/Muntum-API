package com.digniche.muntum.editorpick.service;

import com.digniche.muntum.editorpick.dto.request.EditorPickRequest;
import com.digniche.muntum.editorpick.entity.EditorPick;
import com.digniche.muntum.editorpick.entity.EditorPickProgram;
import com.digniche.muntum.editorpick.repository.EditorPickRepository;
import com.digniche.muntum.editorpick.repository.EditorPickProgramRepository;
import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import com.digniche.muntum.keyword.repository.ProgramKeywordRepository;
import com.digniche.muntum.program.entity.Program;
import com.digniche.muntum.program.entity.ProgramStatus;
import com.digniche.muntum.program.entity.ProgramType;
import com.digniche.muntum.program.repository.ProgramRepository;
import com.digniche.muntum.program.service.ProgramImageService;
import com.digniche.muntum.program.dto.response.ProgramCardResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EditorPickServiceTest {
    private static final UUID PICK_ID = UUID.randomUUID();
    private static final UUID MANAGER = UUID.randomUUID();
    private static final String URL = "https://example.test/cover.png";
    @Mock EditorPickRepository picks;
    @Mock EditorPickProgramRepository links;
    @Mock EditorPickImageService images;
    @Mock ProgramRepository programs;
    @Mock ProgramImageService thumbnails;
    @Mock ProgramKeywordRepository keywords;
    @Mock EditorPickImageService.PreparedImage prepared;
    @Captor ArgumentCaptor<List<EditorPickProgram>> linkCaptor;
    private EditorPickService service;
    private Program a;
    private Program b;
    private EditorPick pick;
    private MockMultipartFile image;

    @BeforeEach
    void setUp() {
        service = new EditorPickService(picks, links, images, programs, thumbnails, keywords);
        a = program("A", ProgramStatus.ACTIVE);
        b = program("B", ProgramStatus.ENDED);
        pick = EditorPick.builder().title("제목").description("설명").imageUrl(URL).build();
        ReflectionTestUtils.setField(pick, "id", PICK_ID);
        ReflectionTestUtils.setField(pick, "createdAt", LocalDateTime.now());
        image = new MockMultipartFile("image", "test.png", "image/png", new byte[]{1});
    }

    @Test
    void createPreservesRequestOrderDespiteDatabaseOrder() {
        List<UUID> ids = List.of(b.getId(), a.getId());
        when(images.prepareRequiredImage(image)).thenReturn(prepared);
        when(programs.findAllById(ids)).thenReturn(List.of(a, b));
        when(images.uploadForChange(prepared, null)).thenReturn(URL);
        when(picks.saveAndFlush(any(EditorPick.class))).thenAnswer(invocation -> {
            EditorPick saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", PICK_ID);
            return saved;
        });
        stubCards(ids);
        var result = service.create(request(ids), image);
        verify(links).saveAllAndFlush(linkCaptor.capture());
        assertEquals(ids, linkCaptor.getValue().stream().map(l -> l.getProgram().getId()).toList());
        assertEquals(List.of(1, 2), linkCaptor.getValue().stream().map(EditorPickProgram::getDisplayOrder).toList());
        assertEquals(ids, result.programs().stream().map(ProgramCardResponse::id).toList());
    }

    @Test
    void duplicateIsRejectedBeforeDatabaseOrUpload() {
        assertError(ErrorCode.DUPLICATE_EDITOR_PICK_PROGRAM,
                () -> service.create(request(List.of(a.getId(), a.getId())), image));
        verifyNoInteractions(programs, picks, links);
        verify(images, never()).uploadForChange(any(), any());
    }

    @Test
    void invalidCountIsRejected() {
        assertError(ErrorCode.INVALID_REQUEST, () -> service.create(request(List.of()), image));
        verifyNoInteractions(programs, picks, links);
        verify(images, never()).uploadForChange(any(), any());
    }

    @Test
    void missingProgramIsRejectedBeforeUpload() {
        List<UUID> ids = List.of(a.getId());
        when(programs.findAllById(ids)).thenReturn(List.of());
        assertError(ErrorCode.PROGRAM_NOT_FOUND, () -> service.create(request(ids), image));
        verify(images, never()).uploadForChange(any(), any());
        verifyNoInteractions(picks, links);
    }

    @Test
    void hiddenProgramIsRejectedBeforeUpload() {
        a.updateStatus(ProgramStatus.HIDDEN);
        assertUnconnectable(a);
    }

    @Test
    void logicallyDeletedActiveProgramIsRejectedBeforeUpload() {
        a.softDelete(MANAGER);
        assertUnconnectable(a);
    }

    @Test
    void deletedStatusIsRejectedEvenWithNullDeletedAt() {
        a.updateStatus(ProgramStatus.DELETED);
        assertUnconnectable(a);
    }

    @Test
    void updateReplacesLinksAndUpdatesAuditWithoutUploadingImage() {
        List<UUID> ids = List.of(b.getId(), a.getId());
        when(picks.findByIdForUpdate(PICK_ID)).thenReturn(Optional.of(pick));
        when(programs.findAllById(ids)).thenReturn(List.of(a, b));
        when(picks.updateModifiedAudit(eq(PICK_ID), any(LocalDateTime.class), eq(MANAGER))).thenReturn(1);
        when(picks.findByIdAndDeletedAtIsNull(PICK_ID)).thenReturn(Optional.of(pick));
        when(links.findAllByEditorPickId(PICK_ID)).thenReturn(List.of(link(b, 1), link(a, 2)));
        stubCards(ids);
        var result = service.update(PICK_ID, request(ids), null, MANAGER);
        InOrder inOrder = inOrder(picks, links);
        inOrder.verify(picks).findByIdForUpdate(PICK_ID);
        inOrder.verify(links).deleteAllByEditorPickId(PICK_ID);
        inOrder.verify(links).saveAllAndFlush(linkCaptor.capture());
        inOrder.verify(picks).updateModifiedAudit(eq(PICK_ID), any(LocalDateTime.class), eq(MANAGER));
        inOrder.verify(picks).findByIdAndDeletedAtIsNull(PICK_ID);
        assertEquals(ids, linkCaptor.getValue().stream().map(l -> l.getProgram().getId()).toList());
        assertEquals(URL, result.imageUrl());
        verify(images, never()).uploadForChange(any(), any());
    }

    @Test
    void softDeleteDoesNotDeleteImageOrLinks() {
        when(picks.findByIdForUpdate(PICK_ID)).thenReturn(Optional.of(pick));
        service.delete(PICK_ID, MANAGER);
        assertNotNull(pick.getDeletedAt());
        assertEquals(MANAGER, pick.getDeletedBy());
        verifyNoInteractions(links, images);
    }

    @Test
    void managerListCountsLinksInOneBatch() {
        when(picks.findByDeletedAtIsNull(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(pick)));
        EditorPickProgramRepository.ProgramCount count = mock(EditorPickProgramRepository.ProgramCount.class);
        when(count.getEditorPickId()).thenReturn(PICK_ID);
        when(count.getProgramCount()).thenReturn(3L);
        when(links.countByEditorPickIds(List.of(PICK_ID))).thenReturn(List.of(count));
        var result = service.getManagerList(null, 0, 20);
        assertEquals(3L, result.content().get(0).programCount());
        verify(links).countByEditorPickIds(List.of(PICK_ID));
    }

    @Test
    void publicListUsesStableLatestSortAndDoesNotLoadPrograms() {
        when(picks.findByDeletedAtIsNull(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(pick)));
        assertEquals(PICK_ID, service.getPublicList(0, 5).content().get(0).id());
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(picks).findByDeletedAtIsNull(captor.capture());
        assertEquals(5, captor.getValue().getPageSize());
        assertTrue(captor.getValue().getSort().getOrderFor("createdAt").isDescending());
        assertTrue(captor.getValue().getSort().getOrderFor("id").isDescending());
        verifyNoInteractions(links, thumbnails, keywords);
    }

    @Test
    void publicDetailUsesOnlyPublicQueryAndPreservesItsOrder() {
        when(picks.findByIdAndDeletedAtIsNull(PICK_ID)).thenReturn(Optional.of(pick));
        when(links.findPublicByEditorPickId(PICK_ID, ProgramStatus.PUBLIC_VIEWABLE))
                .thenReturn(List.of(link(b, 1), link(a, 3)));
        List<UUID> ids = List.of(b.getId(), a.getId());
        stubCards(ids);
        var result = service.getPublicDetail(PICK_ID);
        assertEquals(ids, result.programs().stream().map(ProgramCardResponse::id).toList());
        verify(links, never()).findAllByEditorPickId(any());
        verify(thumbnails).getThumbnailMap(ids);
        verify(keywords).findByProgramIdIn(ids);
    }

    @Test
    void publicDetailWithNoPublicProgramsReturnsEmptyList() {
        when(picks.findByIdAndDeletedAtIsNull(PICK_ID)).thenReturn(Optional.of(pick));
        when(links.findPublicByEditorPickId(PICK_ID, ProgramStatus.PUBLIC_VIEWABLE)).thenReturn(List.of());
        assertEquals(List.of(), service.getPublicDetail(PICK_ID).programs());
        verifyNoInteractions(thumbnails, keywords);
    }

    @Test
    void missingOrDeletedPickReturnsNotFoundWithoutLoadingLinks() {
        when(picks.findByIdAndDeletedAtIsNull(PICK_ID)).thenReturn(Optional.empty());
        assertError(ErrorCode.EDITOR_PICK_NOT_FOUND, () -> service.getPublicDetail(PICK_ID));
        verifyNoInteractions(links, thumbnails, keywords);
    }

    private void assertUnconnectable(Program program) {
        List<UUID> ids = List.of(program.getId());
        when(programs.findAllById(ids)).thenReturn(List.of(program));
        assertError(ErrorCode.INVALID_EDITOR_PICK_PROGRAM, () -> service.create(request(ids), image));
        verify(images, never()).uploadForChange(any(), any());
        verifyNoInteractions(picks, links);
    }

    private void assertError(ErrorCode expected, org.junit.jupiter.api.function.Executable action) {
        assertEquals(expected, assertThrows(BusinessException.class, action).getErrorCode());
    }

    private void stubCards(List<UUID> ids) {
        when(thumbnails.getThumbnailMap(ids)).thenReturn(Map.of());
        when(keywords.findByProgramIdIn(ids)).thenReturn(List.of());
    }

    private EditorPickRequest request(List<UUID> ids) {
        return new EditorPickRequest("새 제목", "새 설명", ids);
    }

    private EditorPickProgram link(Program program, int order) {
        return new EditorPickProgram(pick, program, order);
    }

    private Program program(String title, ProgramStatus status) {
        Program p = Program.builder().title(title).programType(ProgramType.EXHIBITION).free(true).build();
        ReflectionTestUtils.setField(p, "id", UUID.randomUUID());
        p.updateStatus(status);
        return p;
    }
}
