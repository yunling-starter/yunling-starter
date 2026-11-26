package com.kmu.yunling.repository;

import com.kmu.yunling.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    /**
     * 按标题查文档。启动时同步种子数据要用它判断「这篇是不是已经有了」。
     *
     * 注意：这假设同一篇文档只有一个标题。
     * 如果允许不同地区出现同名文章，得改成「标题 + 地区」联合判断。
     */
    Optional<Document> findByTitle(String title);
}
