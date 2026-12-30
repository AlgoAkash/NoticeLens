package com.noticelens.extraction;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.noticelens.config.PdfProcessingProperties;
import com.noticelens.config.OcrProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

@Component
public class PdfTextExtractor {
  public record Page(int number, List<String> lines) {}
  public record Document(String text, List<Page> pages, List<Integer> ocrPages) {
    public Document(String text, List<Page> pages) { this(text, pages, List.of()); }
  }
  private record Fragment(float x, float y, String text) {}
  public static class LimitExceeded extends IOException {
    public LimitExceeded(String message) { super(message); }
  }
  private final PdfProcessingProperties limits;
  private final PdfOcrService ocr;

  public PdfTextExtractor() { this(PdfProcessingProperties.defaults()); }
  public PdfTextExtractor(PdfProcessingProperties limits) {
    this(limits, new PdfOcrService(OcrProperties.defaults()));
  }
  @Autowired
  public PdfTextExtractor(PdfProcessingProperties limits, PdfOcrService ocr) {
    this.limits = limits;
    this.ocr = ocr;
  }

  // PDFBox supplies positioned text runs. Reassemble runs on the same baseline,
  // retaining page boundaries so a continuation cannot cross a page boundary.
  private static class PositionedStripper extends PDFTextStripper {
    private final List<Page> pages = new ArrayList<>();
    private List<Fragment> fragments;
    private final int firstPage;
    private final int maxCharacters;
    private int characters;
    PositionedStripper(int firstPage, int lastPage, int characters, int maxCharacters) throws IOException {
      this.firstPage = firstPage;
      this.characters = characters;
      this.maxCharacters = maxCharacters;
      setStartPage(firstPage);
      setEndPage(lastPage);
      setSortByPosition(true);
    }
    @Override protected void startPage(PDPage page) throws IOException {
      super.startPage(page);
      fragments = new ArrayList<>();
    }
    @Override protected void writeString(String text, List<TextPosition> positions) {
      if (!positions.isEmpty() && !text.isBlank()) {
        var first = positions.get(0);
        fragments.add(new Fragment(first.getXDirAdj(), first.getYDirAdj(), text));
      }
    }
    @Override protected void endPage(PDPage page) throws IOException {
      var rows = new ArrayList<List<Fragment>>();
      fragments.sort(Comparator.comparingDouble(Fragment::y).thenComparingDouble(Fragment::x));
      for (var fragment : fragments) {
        if (rows.isEmpty() || Math.abs(rows.get(rows.size()-1).get(0).y() - fragment.y()) > 2.5f)
          rows.add(new ArrayList<>());
        rows.get(rows.size()-1).add(fragment);
      }
      var lines = new ArrayList<String>();
      for (var row : rows) {
        row.sort(Comparator.comparingDouble(Fragment::x));
        String line = String.join(" ", row.stream().map(Fragment::text).toList()).strip().replaceAll("\\h+", " ");
        if (!line.isEmpty()) lines.add(line);
      }
      int number = firstPage + pages.size();
      long nextCount = (long) characters + (number > 1 ? 1 : 0) + String.join("\n", lines).length();
      if (nextCount > maxCharacters)
        throw new LimitExceeded("PDF text exceeds " + maxCharacters + " characters.");
      characters = (int) nextCount;
      pages.add(new Page(number, List.copyOf(lines)));
      super.endPage(page);
    }
  }

  public Document extract(byte[] bytes) throws IOException {
    try (var document = Loader.loadPDF(bytes)) {
      int pageCount = document.getNumberOfPages();
      if (pageCount > limits.maxPages()) throw new LimitExceeded("PDF exceeds " + limits.maxPages() + " pages.");
      var pages = new ArrayList<Page>();
      int characters = 0;
      for (int first = 1; first <= pageCount;) {
        int last = (int) Math.min((long) pageCount, (long) first + limits.batchSize() - 1);
        var stripper = new PositionedStripper(first, last, characters, limits.maxTextCharacters());
        stripper.getText(document);
        pages.addAll(stripper.pages);
        characters = stripper.characters;
        first = last + 1;
      }
      var ocrPages = new ArrayList<Integer>();
      {
        int attempts = 0;
        long textCharacters = pages.stream().mapToLong(p -> String.join("\n", p.lines()).length()).sum();
        for (int i = 0; i < pages.size(); i++) {
          boolean sparse = String.join(" ", pages.get(i).lines()).length() < 40;
          boolean image = false;
          var resources = document.getPage(i).getResources();
          if (sparse && resources != null) {
            for (var name : resources.getXObjectNames()) {
              if (resources.getXObject(name) instanceof PDImageXObject) { image = true; break; }
            }
          }
          if (!pages.get(i).lines().isEmpty() && !image) continue;
          if (!ocr.enabled()) {
            if (image) throw new PdfOcrService.OcrFailure("Page " + (i + 1) + " requires OCR, which is disabled.");
            continue;
          }
          if (++attempts > ocr.maxPages())
            throw new LimitExceeded("PDF exceeds the " + ocr.maxPages() + " page OCR limit.");
          String recognized = ocr.recognize(document, i);
          if (!recognized.isBlank()) {
            textCharacters += recognized.length() - String.join("\n", pages.get(i).lines()).length();
            if (textCharacters > limits.maxTextCharacters())
              throw new LimitExceeded("PDF text exceeds " + limits.maxTextCharacters() + " characters.");
            pages.set(i, new Page(i + 1, recognized.lines().map(String::strip).filter(s -> !s.isEmpty()).toList()));
            ocrPages.add(i + 1);
          }
        }
      }
      var text = String.join("\f", pages.stream().map(p -> String.join("\n", p.lines())).toList()).strip();
      if (text.length() > limits.maxTextCharacters())
        throw new LimitExceeded("PDF text exceeds " + limits.maxTextCharacters() + " characters.");
      if (text.isEmpty()) throw new IOException("No selectable PDF text.");
      return new Document(text, List.copyOf(pages), List.copyOf(ocrPages));
    }
  }

  public String extractText(byte[] bytes) throws IOException { return extract(bytes).text(); }
}
