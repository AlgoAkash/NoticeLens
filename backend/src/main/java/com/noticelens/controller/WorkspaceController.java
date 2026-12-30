package com.noticelens.controller;

import com.noticelens.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/workspace")
public class WorkspaceController {
    private final DocumentLibraryService library;
    private final NormalizedEventSearchService search;
    private final StudentEventConflictService conflicts;
    private final ReviewedNoticeController notices;

    public WorkspaceController(DocumentLibraryService library, NormalizedEventSearchService search,
            StudentEventConflictService conflicts, ReviewedNoticeController notices) {
        this.library = library;
        this.search = search;
        this.conflicts = conflicts;
        this.notices = notices;
    }

    @GetMapping("/documents")
    public List<DocumentLibraryService.Series> documents() { return library.list(); }

    @GetMapping("/documents/{id}")
    public List<DocumentLibraryService.Version> documentHistory(@PathVariable UUID id) {
        return library.history(id);
    }

    @GetMapping("/documents/{id}/versions/{version}/pdf")
    public ResponseEntity<byte[]> documentPdf(@PathVariable UUID id, @PathVariable int version) {
        return library.readPdf(id, version)
            .map(bytes -> ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).body(bytes))
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/events")
    public List<NormalizedEventSearchService.Event> events(
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer semester,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        try { return search.search(branch, semester, category, subject, keyword, from, to); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage()); }
    }

    @GetMapping("/conflicts")
    public List<StudentEventConflictService.Conflict> conflicts(
            @RequestParam String branch, @RequestParam int semester) throws Exception {
        try { return conflicts.detect(notices.list(), branch, semester); }
        catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage()); }
    }
}
