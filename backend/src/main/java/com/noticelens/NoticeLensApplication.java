package com.noticelens;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.noticelens.config.PdfProcessingProperties;
import com.noticelens.config.OcrProperties;

@SpringBootApplication
@EnableConfigurationProperties({PdfProcessingProperties.class, OcrProperties.class})
public class NoticeLensApplication {
    public static void main(String[] args) {
        SpringApplication.run(NoticeLensApplication.class, args);
    }
}
