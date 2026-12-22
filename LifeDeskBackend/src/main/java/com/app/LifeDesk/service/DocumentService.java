package com.app.LifeDesk.service;

import java.io.IOException;
import java.util.List;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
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

    private final EmbeddingModel embeddingModel;

    public DocumentService(JdbcClient jdbc, EmbeddingModel embeddingModel) {
        this.jdbc = jdbc;
        this.embeddingModel = embeddingModel;
    }

    public record DocumentInfo(long id, String filename, int pageCount, int chunkCount) {}
    public record ChunkInfo(int chunkIndex, Integer pageNumber, String content) {}

    @Transactional
    public DocumentInfo ingest(MultipartFile file) throws IOException {
        var resource = new ByteArrayResource(file.getBytes());
        List<Document> pages = new PagePdfDocumentReader(resource).get();

        List<Document> cleanedPages = pages.stream()
                .map(p -> p.mutate().text(clean(p.getText())).build())
                .toList();


        List<Document> chunks = splitter.apply(cleanedPages).stream()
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

        List<float[]> vectors = embeddingModel.embed(
                chunks.stream().map(Document::getText).toList());
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            Object page = chunk.getMetadata().get("page_number");
            Integer pageNumber = page instanceof Number n ? n.intValue() : null;
            jdbc.sql("""
        INSERT INTO chunks (document_id, chunk_index, page_number, content, embedding)
        VALUES (:doc, :idx, :page, :content, CAST(:emb AS vector))
        """)
                    .param("doc", docId)
                    .param("emb", toPgVector(vectors.get(i)))
                    .param("idx", i)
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

    private static String toPgVector(float[] v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    public record SearchHit(long documentId, int chunkIndex, Integer pageNumber,
                            double score, String content) {}

    public List<SearchHit> search(String question, int k) {
        String q = toPgVector(embeddingModel.embed(question));
        return jdbc.sql("""
            SELECT document_id, chunk_index, page_number, content,
                   1 - (embedding <=> CAST(:q AS vector)) AS score
            FROM chunks
            WHERE embedding IS NOT NULL
            ORDER BY embedding <=> CAST(:q AS vector)
            LIMIT :k
            """)
                .param("q", q).param("k", k)
                .query((rs, n) -> new SearchHit(
                        rs.getLong("document_id"), rs.getInt("chunk_index"),
                        (Integer) rs.getObject("page_number"),
                        rs.getDouble("score"), rs.getString("content")))
                .list();
    }
    private static String clean(String s) {
        return s.replaceAll("[ \\t]+", " ")
                .replaceAll(" ?\\n ?", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}