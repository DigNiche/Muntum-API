package com.digniche.muntum.editorpick.entity;

import com.digniche.muntum.global.exception.BusinessException;
import com.digniche.muntum.global.exception.ErrorCode;
import com.digniche.muntum.program.entity.Program;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class EditorPickEntityTest {
    private static final String URL = "https://example.test/cover.png";

    private EditorPick pick() {
        return EditorPick.builder().title("제목").description("설명").imageUrl(URL).build();
    }

    @Test
    void validContentCanBeUpdatedAndSoftDeleted() {
        EditorPick pick = pick();
        pick.update("새 제목", "새 설명", URL);
        assertEquals("새 제목", pick.getTitle());
        assertEquals("새 설명", pick.getDescription());
        UUID manager = UUID.randomUUID();
        pick.softDelete(manager);
        assertNotNull(pick.getDeletedAt());
        assertEquals(manager, pick.getDeletedBy());
        assertEquals(URL, pick.getImageUrl());
    }

    @Test
    void invalidContentIsRejectedWithoutChangingExistingFields() {
        EditorPick pick = pick();
        BusinessException e = assertThrows(BusinessException.class,
                () -> pick.update("새 제목", " ", URL));
        assertEquals(ErrorCode.INVALID_REQUEST, e.getErrorCode());
        assertEquals("제목", pick.getTitle());
        assertThrows(BusinessException.class, () -> pick.update("a".repeat(101), "설명", URL));
        assertThrows(BusinessException.class, () -> pick.update("제목", "a".repeat(5001), URL));
        assertThrows(BusinessException.class, () -> pick.update("제목", "설명", null));
        assertThrows(BusinessException.class, () -> pick.softDelete(null));
        assertNull(pick.getDeletedAt());
    }

    @Test
    void linkValidatesOrderAndReferences() {
        EditorPick pick = pick();
        Program program = Program.builder().free(true).build();
        EditorPickProgram link = new EditorPickProgram(pick, program, 5);
        assertSame(program, link.getProgram());
        assertEquals(5, link.getDisplayOrder());
        assertThrows(BusinessException.class, () -> new EditorPickProgram(pick, program, 0));
        assertThrows(BusinessException.class, () -> new EditorPickProgram(pick, program, 6));
        assertThrows(BusinessException.class, () -> new EditorPickProgram(pick, null, 1));
        assertThrows(BusinessException.class, () -> new EditorPickProgram(null, program, 1));
    }
}
