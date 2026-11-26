package com.kmu.yunling.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kmu.yunling.entity.Document;
import com.kmu.yunling.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;

/**
 * 启动时把 seed/documents.json 同步进数据库。
 *
 * 【重要变化】从「只在空库时导入」改成「按标题同步」：
 *   标题已存在 → 更新内容、分类、地区、来源
 *   标题不存在 → 新增
 *
 * 这样 documents.json 就是唯一的数据源：
 * 想加文档，改 JSON、重启，数据库自动跟上。
 *
 * 为什么用标题判断而不是 id？
 *   因为 JSON 里没有 id —— id 是数据库生成的。标题是你唯一能稳定控制的标识。
 *
 * 已知局限：从 JSON 里删掉的文档，数据库里不会自动删除。
 * 要删就去 h2-console 手动 DELETE。
 */
@Component
public class DocumentSeedLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DocumentSeedLoader.class);

    private final DocumentRepository documentRepository;
    private final ObjectMapper objectMapper;

    public DocumentSeedLoader(DocumentRepository documentRepository, ObjectMapper objectMapper) {
        this.documentRepository = documentRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(String... args) throws Exception {

        ClassPathResource resource = new ClassPathResource("seed/documents.json");
        if (!resource.exists()) {
            log.warn("没找到 seed/documents.json，知识库保持不变");
            return;
        }

        List<Document> docs;
        try (InputStream in = resource.getInputStream()) {
            docs = objectMapper.readValue(in, new TypeReference<List<Document>>() { });
        }

        int added = 0;
        int updated = 0;

        for (Document incoming : docs) {
            Optional<Document> existing = documentRepository.findByTitle(incoming.getTitle());

            if (existing.isPresent()) {
                Document target = existing.get();
                target.setCategory(incoming.getCategory());
                target.setRegion(incoming.getRegion());
                target.setSourceUrl(incoming.getSourceUrl());
                target.setContent(incoming.getContent());
                documentRepository.save(target);
                updated++;
            } else {
                documentRepository.save(incoming);
                added++;
            }
        }

        log.info("知识库同步完成：新增 {} 篇，更新 {} 篇，当前共 {} 篇",
                added, updated, documentRepository.count());
    }
}
