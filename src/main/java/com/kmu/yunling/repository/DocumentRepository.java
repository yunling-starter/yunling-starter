package com.kmu.yunling.repository;

import com.kmu.yunling.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, Long> {
}