# 建表任务（你自己写）

这个目录留给你放建表 SQL，例如 `sql/01_schema.sql`。

**为什么要手写 SQL，而不是让 Hibernate 的 `ddl-auto: update` 自动建表？**

因为面试官会问「你这个表为什么这么设计、加了什么索引」。自动生成的表你答不上来。
所以流程是：**先手写 DDL → 开发期用 `ddl-auto: update` 兜底 → 部署前改成 `validate`。**

---

## 需要设计的表（四张，够了）

### 1. `users`

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | 主键 |
| username | VARCHAR(50) UNIQUE | 用户名 |
| password_hash | VARCHAR(100) | **BCrypt 哈希，绝不存明文** |
| nickname | VARCHAR(50) | 昵称 |
| created_at | DATETIME | 创建时间 |
| updated_at | DATETIME | 更新时间 |

**要想清楚**：用户名加唯一索引，为什么？不唯一会发生什么？

---

### 2. `conversations`

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | 主键 |
| user_id | BIGINT | 外键 → users.id |
| title | VARCHAR(100) | 会话标题（取第一条问题前 20 字） |
| created_at | DATETIME | |
| updated_at | DATETIME | 最近一条消息的时间 |

**要想清楚**：`user_id` 上要不要建索引？查询「某用户的全部会话」时会走什么？

---

### 3. `messages`

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| conversation_id | BIGINT | 外键 → conversations.id |
| role | VARCHAR(20) | `user` / `assistant` |
| content | TEXT | 消息正文 |
| citations_json | JSON / TEXT | 引用来源（JSON 数组） |
| latency_ms | INT | 本条响应耗时 |
| cost_yuan | DECIMAL(10,6) | 本条成本 |
| created_at | DATETIME | |

**要想清楚**：`(conversation_id, created_at)` 要不要建联合索引？为什么单列索引可能不够？

---

### 4. `documents` 与 `chunks`

| 表 | 关键字段 |
|---|---|
| `documents` | id, title, category, region, source_url, collected_at, content |
| `chunks` | id, doc_id, chunk_index, content, char_len, embedding_id |

**要想清楚**：`chunks.doc_id` 上建索引的作用是什么？删一篇文档时，它的 chunks 怎么处理（级联删除还是软删）？

---

## 交付标准

- [ ] `sql/01_schema.sql` 能在一个空库上直接执行成功
- [ ] 每张表都有 `created_at`
- [ ] 每个外键都有索引
- [ ] 字段类型选得有理有据（能用 INT 就不用 BIGINT，能用 VARCHAR(50) 就别用 TEXT）
- [ ] 能在纸上解释每一张表的每一个字段为什么存在

> 最后一条是真正的验收。画不出来，说明表不是你的。
