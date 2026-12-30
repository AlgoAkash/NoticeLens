package com.noticelens;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.noticelens.config.PdfProcessingProperties;

@SpringBootApplication
@EnableConfigurationProperties(PdfProcessingProperties.class)
public class NoticeLensApplication {
    public static void main(String[] args) {
        SpringApplication.run(NoticeLensApplication.class, args);
    }
}
