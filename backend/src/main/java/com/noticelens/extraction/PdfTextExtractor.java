package com.noticelens.extraction;

import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

public class PdfTextExtractor {
    public String extractText(byte[] pdfBytes) throws IOException {
        try (var document = Loader.loadPDF(pdfBytes)) {
          if (document.getNumberOfPages() > 50)
          throw new IOException("PDF exceeds 50 pages.");
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(document).strip();
            if (text.isEmpty()) throw new IOException("No selectable PDF text.");
            if (text.length() > 200_000) throw new IOException("PDF text is too long.");
            return text;
        }
    }
}
