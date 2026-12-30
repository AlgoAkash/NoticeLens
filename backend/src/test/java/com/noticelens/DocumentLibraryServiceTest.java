package com.noticelens;

import com.noticelens.service.DocumentLibraryService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class DocumentLibraryServiceTest {
    @Autowired DocumentLibraryService library;

    private byte[] pdf(int pages) throws Exception {
        try (var doc = new PDDocument();
             var out = new ByteArrayOutputStream()) {
            for (int i = 0; i < pages; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void duplicateDoesNotCreateNewVersion() throws Exception {
        UUID series = UUID.randomUUID();
        byte[] bytes = pdf(1);
        var first = library.register(series, "Exam", "original.pdf", bytes);
        var repeated = library.register(series, "Exam", "copy.pdf", bytes);
        assertFalse(first.duplicate());
        assertTrue(repeated.duplicate());
        assertEquals(first.version(), repeated.version());
        assertEquals(1, library.history(series).size());
    }

    @Test
    void preservesOriginalAndRevisedPdf() throws Exception {
        UUID series = UUID.randomUUID();
        byte[] original = pdf(1);
        byte[] revised = pdf(2);
        library.register(series, "Exam", "v1.pdf", original);
        var second = library.register(series, "Exam", "v2.pdf", revised);
        assertEquals(2, second.version().versionNumber());
        assertEquals(2, library.history(series).size());
        assertArrayEquals(original, library.readPdf(series, 1).orElseThrow());
        assertArrayEquals(revised, library.readPdf(series, 2).orElseThrow());
        assertTrue(library.readPdf(series, 3).isEmpty());
    }

    @Test
    void sharesIdenticalPdfAcrossSeries() throws Exception {
        byte[] bytes = pdf(1);
        var first = library.register(UUID.randomUUID(), "First", "a.pdf", bytes);
        var second = library.register(UUID.randomUUID(), "Second", "b.pdf", bytes);
        assertEquals(first.version().pdfId(), second.version().pdfId());
        assertNotEquals(first.version().seriesId(), second.version().seriesId());
    }

    @Test
    void rejectsInvalidPdf() {
        UUID series = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () ->
            library.register(series, "Exam", "bad.pdf", new byte[]{1, 2, 3}));
        assertTrue(library.history(series).isEmpty());
    }
}