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

        long existing = documentRepository.count();
        if (existing > 0) {
            log.info("知识库已有 {} 篇文档，跳过初始化", existing);
            return;
        }

        ClassPathResource resource = new ClassPathResource("seed/documents.json");
        if (!resource.exists()) {
            log.warn("没找到 seed/documents.json，知识库为空");
            return;
        }

        try (InputStream in = resource.getInputStream()) {
            List<Document> docs = objectMapper.readValue(in, new TypeReference<List<Document>>() { });
            documentRepository.saveAll(docs);
            log.info("已导入 {} 篇示例文档，可以用 /api/chat 测试检索了", docs.size());
        }
    }
}