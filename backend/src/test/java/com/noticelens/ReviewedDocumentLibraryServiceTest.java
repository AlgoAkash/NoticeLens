package com.noticelens;

import com.noticelens.controller.ReviewedNoticeController;
import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.extraction.*;
import com.noticelens.service.ReviewedDocumentLibraryService;
import com.noticelens.service.SourcePdfStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class ReviewedDocumentLibraryServiceTest {
    @Autowired ReviewedNoticeController controller;
    @Autowired ReviewedDocumentLibraryService library;
    @Autowired SourcePdfStore pdfs;

    private byte[] bytes(String file) throws Exception {
        return Files.readAllBytes(Path.of(
            "../docs/NoticeLens_Mixed_Campus_Test_Pack/notices", file));
    }

    private Notice save(UUID id, String file) throws Exception {
        byte[] content = bytes(file);
        var doc = new PdfTextExtractor().extract(content);
        var extracted = new StructuredNoticeEventExtractor().extract(doc);
        return controller.save(new Notice(id, file, "QA fixture", doc.text(),
            List.of(), extracted.events(), List.of(), "PDF-TEST",
            pdfs.save(content), doc.ocrPages()));
    }

    @Test
    void preservesOriginalAndRevisedPdfs() throws Exception {
        UUID id = UUID.randomUUID();
        var original = save(id, "01_placement_original.pdf");
        var revised = save(id, "02_placement_revised.pdf");
        var history = library.history(id);
        assertEquals(2, history.size());
        assertEquals(original.sourcePdfId(), history.get(0).sourcePdfId());
        assertFalse(history.get(0).current());
        assertEquals(revised.sourcePdfId(), history.get(1).sourcePdfId());
        assertTrue(history.get(1).current());
        assertArrayEquals(bytes("01_placement_original.pdf"),
            pdfs.find(history.get(0).sourcePdfId()).getFirst());
        assertArrayEquals(bytes("02_placement_revised.pdf"),
            pdfs.find(history.get(1).sourcePdfId()).getFirst());
        assertEquals(4, revised.events().size());
    }

    @Test
    void findsRenamedHistoricalPdfWithoutRollingBack() throws Exception {
        UUID id = UUID.randomUUID();
        var original = save(id, "01_placement_original.pdf");
        var revised = save(id, "02_placement_revised.pdf");
        String renamedHash = pdfs.save(bytes("16_duplicate_placement_renamed.pdf"));
        assertEquals(original.sourcePdfId(), renamedHash);
        var duplicate = library.findDuplicate(UUID.randomUUID(), renamedHash).orElseThrow();
        assertEquals(id, duplicate.id());
        assertEquals(revised.sourcePdfId(), duplicate.sourcePdfId());
        assertTrue(library.findDuplicate(id, renamedHash).isPresent());
        assertTrue(library.findDuplicate(id, revised.sourcePdfId()).isEmpty());
        assertEquals(2, library.history(id).size());
    }
}