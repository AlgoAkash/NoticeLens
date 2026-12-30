package com.noticelens.extraction;

import com.noticelens.config.OcrProperties;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Component;

@Component
public class PdfOcrService {
  public static class OcrFailure extends IOException {
    public OcrFailure(String message) { super(message); }
  }
  private final OcrProperties config;
  private final Semaphore slots = new Semaphore(1);
  public PdfOcrService(OcrProperties config) { this.config = config; }
  public boolean enabled() { return config.enabled(); }
  public int maxPages() { return config.maxPages(); }

  // Empty text pages can also be genuinely blank. Avoid starting OCR for blank images.
  public String recognize(PDDocument document, int index) throws IOException {
    var page = document.getPage(index).getCropBox();
    double area = (double) page.getWidth() * page.getHeight();
    if (!Double.isFinite(area) || area <= 0) throw new OcrFailure("Invalid PDF page dimensions.");
    float scale = (float) Math.min(config.dpi() / 72.0, Math.sqrt(config.maxPixels() / area));
    if (page.getWidth() * scale > 20000 || page.getHeight() * scale > 20000)
      throw new OcrFailure("PDF page dimensions exceed the OCR limit.");
    if (!slots.tryAcquire()) throw new OcrFailure("OCR is busy. Try again shortly.");
    Path directory = null;
    Process process = null;
    try {
      BufferedImage image = new PDFRenderer(document).renderImage(index, scale, ImageType.GRAY);
      boolean ink = false;
      for (int y = 0; y < image.getHeight() && !ink; y++)
        for (int x = 0; x < image.getWidth(); x++)
          if ((image.getRGB(x, y) & 0xffffff) < 0xf5f5f5) { ink = true; break; }
      if (!ink) { image.flush(); return ""; }
      directory = Files.createTempDirectory("noticelens-ocr-");
      Path input = directory.resolve("page.png"), output = directory.resolve("result");
      try { ImageIO.write(image, "png", input.toFile()); } finally { image.flush(); }
      try {
        process = new ProcessBuilder(config.executable(), input.toString(), output.toString(),
            "-l", config.language(), "--psm", "6")
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
      } catch (IOException ex) {
        throw new OcrFailure("OCR requires Tesseract. Install it or configure OCR_EXECUTABLE.");
      }
      if (!process.waitFor(config.timeoutSeconds(), TimeUnit.SECONDS)) {
        process.destroyForcibly();
        throw new OcrFailure("OCR timed out on page " + (index + 1) + ".");
      }
      if (process.exitValue() != 0 || !Files.exists(Path.of(output + ".txt")))
        throw new OcrFailure("OCR failed on page " + (index + 1) + ". Check the Tesseract language installation.");
      if (Files.size(Path.of(output + ".txt")) > 2_000_000)
        throw new OcrFailure("OCR output exceeds the page limit.");
      String text = Files.readString(Path.of(output + ".txt")).strip();
      if (text.isEmpty()) throw new OcrFailure("No text recognized on page " + (index + 1) + ". Check the original PDF.");
      return text;
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new OcrFailure("OCR was interrupted.");
    } finally {
      if (process != null && process.isAlive()) process.destroyForcibly();
      if (directory != null) {
        try (var files = Files.list(directory)) {
          for (Path path : files.toList()) Files.deleteIfExists(path);
        } catch (IOException ignored) {}
        try { Files.deleteIfExists(directory); } catch (IOException ignored) {}
      }
      slots.release();
    }
  }
}
