package com.app.LifeDesk.service;

import java.io.IOException;
import java.util.List;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentService {

    private final JdbcClient jdbc;
    private final TokenTextSplitter splitter = TokenTextSplitter.builder()
            .withChunkSize(500)
            .build();

    public DocumentService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record DocumentInfo(long id, String filename, int pageCount, int chunkCount) {}
    public record ChunkInfo(int chunkIndex, Integer pageNumber, String content) {}

    @Transactional
    public DocumentInfo ingest(MultipartFile file) throws IOException {
        var resource = new ByteArrayResource(file.getBytes());
        List<Document> pages = new PagePdfDocumentReader(resource).get();

        List<Document> chunks = splitter.apply(pages).stream()
                .filter(d -> d.getText() != null && !d.getText().isBlank())
                .toList();

        if (chunks.isEmpty()) {
            throw new IllegalArgumentException(
                    "No extractable text found. This may be a scanned PDF (needs OCR).");
        }

        Long docId = jdbc.sql("""
                INSERT INTO documents (filename, page_count)
                VALUES (:filename, :pages) RETURNING id
                """)
                .param("filename", file.getOriginalFilename())
                .param("pages", pages.size())
                .query(Long.class).single();

        int index = 0;
        for (Document chunk : chunks) {
            Object page = chunk.getMetadata().get("page_number");
            Integer pageNumber = page instanceof Number n ? n.intValue() : null;
            jdbc.sql("""
                    INSERT INTO chunks (document_id, chunk_index, page_number, content)
                    VALUES (:doc, :idx, :page, :content)
                    """)
                    .param("doc", docId)
                    .param("idx", index++)
                    .param("page", pageNumber)
                    .param("content", chunk.getText())
                    .update();
        }
        return new DocumentInfo(docId, file.getOriginalFilename(), pages.size(), chunks.size());
    }

    public List<DocumentInfo> list() {
        return jdbc.sql("""
                SELECT d.id, d.filename, d.page_count,
                       (SELECT count(*) FROM chunks c WHERE c.document_id = d.id) AS chunk_count
                FROM documents d ORDER BY d.uploaded_at DESC
                """)
                .query((rs, n) -> new DocumentInfo(
                        rs.getLong("id"), rs.getString("filename"),
                        rs.getInt("page_count"), rs.getInt("chunk_count")))
                .list();
    }

    public List<ChunkInfo> chunks(long documentId) {
        return jdbc.sql("""
                SELECT chunk_index, page_number, content FROM chunks
                WHERE document_id = :id ORDER BY chunk_index
                """)
                .param("id", documentId)
                .query((rs, n) -> new ChunkInfo(
                        rs.getInt("chunk_index"),
                        (Integer) rs.getObject("page_number"),
                        rs.getString("content")))
                .list();
    }
}