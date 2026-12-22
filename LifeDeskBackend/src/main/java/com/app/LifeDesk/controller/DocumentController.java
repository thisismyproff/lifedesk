package com.app.LifeDesk.controller;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import com.app.LifeDesk.service.DocumentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService service;

    public DocumentController(DocumentService service) {
        this.service = service;
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty() || !"application/pdf".equals(file.getContentType())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Please upload a PDF file."));
        }
        try {
            return ResponseEntity.ok(service.ingest(file));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.unprocessableEntity().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping
    public List<DocumentService.DocumentInfo> list() {
        return service.list();
    }

    @GetMapping("/{id}/chunks")
    public List<DocumentService.ChunkInfo> chunks(@PathVariable long id) {
        return service.chunks(id);
    }


    @GetMapping("/search")
    public List<DocumentService.SearchHit> search(@RequestParam String q,
                                                  @RequestParam(defaultValue = "4") int k) {
        return service.search(q, k);
    }

}