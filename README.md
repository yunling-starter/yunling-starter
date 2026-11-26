# 云岭智游 · 云南文旅 AI 问答系统

> 一个能讲出「为什么这么设计」的学生项目。
> 目标不是做产品，是证明你会设计对比实验、会看数据、能讲清技术取舍。

---

## 一、今天 90 分钟，把这条链路跑通

你现在什么都不用装 —— JDK 17、Maven、Git 机器上都已经有了。

```
# 第 1 步：编译（第一次会下载依赖，约 3—5 分钟）
mvn -B -DskipTests package

# 第 2 步：启动
mvn spring-boot:run

# 第 3 步：打开浏览器验证
#   http://localhost:8080/api/health
#   http://localhost:8080/h2-console
```

看到 `{"status":"ok","service":"yunling",...}` 就算成功。

**然后用 PowerShell 测一下对话接口：**

```powershell
curl.exe -X POST http://localhost:8080/api/chat `
  -H "Content-Type: application/json" `
  -d "{\"question\":\"三天两夜大理怎么玩\"}"
```

返回里 `answer` 是占位文字，`citations` 是空数组 —— 这是故意的。**这些空缺就是接下来八周你要填的东西。**

### 今日清单

- [ ] 把项目从 OneDrive 目录复制到 **非 OneDrive、非中文路径**，例如 `D:\dev\yunling`
- [ ] `mvn -B -DskipTests package` 编译通过
- [ ] `mvn spring-boot:run` 启动，`/api/health` 返回 ok
- [ ] PowerShell 调通 `/api/chat`，看到占位回答
- [ ] 打开 `/h2-console`，JDBC URL 填 `jdbc:h2:file:./data/yunling`，用户名 `sa`，密码空，能进
- [ ] `git init` + 首次提交，推到自己的 GitHub（仓库设为 Private 也行，只要面试时能打开）
- [ ] 在纸上画出「浏览器 → Controller → Service → 模型」的调用链（画不出就重看一遍代码）

> 最后一条是今天的真正验收标准。代码跑通不算学会，**能脱稿画出链路才算。**

---

## 二、目录结构

```
yunling/
├─ pom.xml                         依赖清单（版本别乱改）
├─ docker-compose.yml              第 8 周部署时启 MySQL
├─ .gitignore                      已排除 data/ 和 target/
├─ README.md                       本文件
├─ docs/
│  ├─ 数据与评测.md                 项目最核心的部分，务必精读
│  └─ 协作规范.md                   三人分工、Git 规范、每周节奏
├─ sql/                            建表语句（你自己写，不要交给 Hibernate 自动生成）
└─ src/main/
   ├─ java/com/kmu/yunling/
   │  ├─ YunlingApplication.java    启动类
   │  └─ controller/
   │     ├─ HealthController.java   健康检查
   │     └─ ChatController.java     ★ 你的主战场
   └─ resources/
      └─ application.yml            h2 / mysql 两套配置
```

`ChatController` 里有两个关键注释：`callLlm()` 是第 2 周要改的地方，`citations` 是第 3 周要填的地方。

---

## 三、八周任务清单（2026.11.16 — 2027.01.10）

每周只有 **约 4 小时**（周末两个下午各 2 小时）。所以每一格都很小 —— 这不是打折版，这是你能真正做完的版本。

| 周 | 日期 | 任务 | 产出 | 耗时 |
|---|---|---|---|---|
| **P1** | 11.16–11.22 | 跑通骨架；读懂三层结构；`git init` 首次提交 | 公网外的本地可运行版本 + GitHub 仓库 | 4h |
| **P2** | 11.23–11.29 | **自己设计 users 表**并写建表 SQL；实现注册接口（密码用 BCrypt） | `POST /api/auth/register` 可用 | 6h |
| **P3** | 11.30–12.06 | 登录接口 + JWT 签发与校验；统一返回体；全局异常处理 | `POST /api/auth/login` 返回 token；带 token 可访问受保护接口 | 6h |
| **P4** | 12.07–12.13 | 把 `callLlm()` 换成真实模型调用；配置 API Key 走环境变量；加超时与重试 | `POST /api/chat` 返回真实回答 | 5h |
| **P5** | 12.14–12.20 | **自己设计 conversations / messages 表**；保存对话历史；查询某会话全部消息 | `GET /api/conversations/{id}` 可用 | 5h |
| **P6** | 12.21–12.27 | **项目暂停**，期末复习 | — | 0 |
| **P7** | 12.28–01.03 | **项目暂停**，期末考试 | — | 0 |
| **P8** | 01.04–01.10 | 打包 `mvn package`；买云服务器；部署并跑起来 | 公网链接可访问 `/api/health` | 6h |

**累计约 32 小时。** 如果哪周超时，砍功能不砍验收 —— 比如 P3 的「统一返回体」可以后补，但 JWT 校验必须自己写出来。

> 寒假（P9—P16）再上检索与评测：Python + FastAPI + Chroma，答案带引用，跑第一组对比实验。那是项目真正出彩的部分，但前提是这八周的地基是真的。

---

## 四、协作方式：用 Agent 做，但你必须审得动

目标不是「会敲代码」，是「能判断代码对不对，并且能改对」。

每一刀都走同一个循环：**说 → 审 → 破 → 记**。详见 [`docs/Agent协作手册.md`](docs/Agent协作手册.md)。

**三条红线：**

1. **不许提交你没读过的代码。** 一行都不行。
2. **不许接受「看不懂但能跑」。** 能跑是最低标准，不是合格标准。
3. **每刀结束时，必须能手改一处。** 改长度限制、加一个判断都算。做不到就是没读懂。

> 你之前两个课程设计都是 AI 跑出来的，问题不在用了 AI，在于**你不知道它为什么那么写**，所以导师追问两句就露馅。
> 这一次 AI 照样帮你写，但每一行都要过你的「预测—验证」，答不上来的地方会被追问。

`docs/第一刀-用户注册.md` 现在是**参考实现**，用途变了：拿来和 agent 生成的结果逐段对照，**差异处就是你该重点审的地方**。

---

## 五、六个必踩的坑（提前告诉你）

| 坑 | 现象 | 解法 |
|---|---|---|
| **中文乱码** | 控制台或接口返回 `???` | 控制台先执行 `chcp 65001`；`application.yml` 已配 UTF-8，别改 |
| **端口被占** | `Port 8080 was already in use` | `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081` |
| **H2 数据丢了** | 重启后数据没了 | 数据在 `./data/yunling.mv.db`，删掉即重置；别把 `data/` 提交到 Git |
| **项目放 OneDrive** | 编译卡顿、文件被锁 | **必须**挪到 `D:\dev\` 这类本地路径 |
| **Maven 下载慢** | 卡在 Downloading | 在 `~/.m2/settings.xml` 配阿里云镜像（见下） |
| **Java 版本不对** | `invalid target release: 17` | `java -version` 必须是 17；项目不支持 8 和 11 |

阿里云镜像（可选，放在 `C:\Users\你的用户名\.m2\settings.xml`）：

```xml
<settings>
  <mirrors>
    <mirror>
      <id>aliyun</id>
      <mirrorOf>central</mirrorOf>
      <url>https://maven.aliyun.com/repository/public</url>
    </mirror>
  </mirrors>
</settings>
```

---

## 六、学习资源（只看官方文档）

- Spring Boot 官方文档：https://docs.spring.io/spring-boot/
- Spring Data JPA：https://docs.spring.io/spring-data/jpa/reference/
- H2 数据库：https://www.h2database.com/html/main.html
- DeepSeek API：https://platform.deepseek.com/api-docs/

**不要看 B 站「三小时精通 Spring Boot」这类课。** 遇到具体问题时查文档，效率高十倍。

---

## 七、这个项目最终要交出的东西

到 2028 年 3 月复试时，你手上应该有：

1. 一个能公网访问的系统（哪怕很简陋）
2. 一份评测报告：`Recall@5 62% → 89%`、`P95 延迟 3.2s → 1.1s`、`单次成本 0.08 → 0.02 元`
3. 一张架构图，能讲清每个模块为什么这么选
4. 一段 5 分钟演示视频
5. 一个干净的 Git 仓库：有 README、有 Issue、commit message 是人话

**面试官问「这个项目你做了什么」，你能讲 15 分钟 —— 这就是全部目标。**
