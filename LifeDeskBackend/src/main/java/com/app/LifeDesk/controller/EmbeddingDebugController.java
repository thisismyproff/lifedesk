package com.app.LifeDesk.controller;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/debug")
public class EmbeddingDebugController {
    private final EmbeddingModel embeddingModel;

    public EmbeddingDebugController(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    @GetMapping("/embed")
    public Map<String, Object> embed(@RequestParam String text) {
        float[] v = embeddingModel.embed(text);
        return Map.of("dimensions", v.length);
    }
}