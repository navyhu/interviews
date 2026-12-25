# Recall · 程序员面试复习

Vue 3 + TypeScript + Vue I18n，Spring Boot 3 + Java 21，Liquibase 管理 SQLite 和 PostgreSQL。当前为可运行的首版。完整目标见 [设计文档](docs/design.md)。

## 本地试用

启动 Docker Desktop，在仓库根目录运行

```sh
docker compose up --build
```

打开 [题库](http://localhost:8080)，访客可阅读、筛选分类及随机练习。首次启动自带六道双语示例。管理员首次使用 admin@example.com 选择「重设密码」，去 [Mailpit](http://localhost:8025) 查看本地验证码，设置至少八位密码后登录。普通用户只需邮箱和密码即可注册，不验证邮箱归属。Mailpit 会接收所有测试邮件，本地配置只供本人测试，切勿公开映射端口。

Compose 默认使用 SQLite。切换数据库前停止原实例，保留数据卷。

```sh
docker compose down
DB_TYPE=postgresql docker compose --profile postgres up --build
```

数据库相互独立，切换不会自动复制题库和账号。普通停止使用 docker compose --profile postgres down。

## 开发和验证

需要 JDK 21、Maven 3.9、Node 22 以上。应用默认连接 localhost:1025 的 SMTP，重设密码测试可单独启动邮件容器并映射端口。

```sh
docker compose run --rm -d -p 127.0.0.1:1025:1025 mail
(cd web && npm ci && npm run build)
mvn package
ADMIN_EMAIL=admin@example.com java -jar target/interviews-1.0.jar
```

另开终端运行 `cd web && npm run dev` 即可通过 Vite 代理访问后端。单独执行 `mvn test` 使用内存 SQLite 与模拟邮件，测试无需 Docker。前端静态资源在 Maven 打包时从 web/dist 复制进 JAR。

## 题库与 Agent

管理员可在管理面板创建分类、添加双语题目、上传 PNG/JPEG、开启导入审核、生成与撤销密钥。正文支持 Markdown。每把密钥有效 90 天，明文仅创建时展示。开发者调用会话写接口时需发送 X-Interviews: 1 请求头，禁止跨域开放该头。Agent 使用 Authorization Bearer 密钥。

- [按大类、小类收集带原帖证据的真实面经](skills/collect-real-interviews/SKILL.md)
- [按分类搜索](skills/discover-interview-questions/SKILL.md)
- [按清单导入](skills/import-question-list/SKILL.md)
- [双语 JSON 数组示例](skills/example.json)

从仓库根目录使用共享脚本。将 INTERVIEWS_TEST_KEY 填入 skills/.env，脚本每次启动自动读取，终端同名环境变量优先。请勿提交密钥。默认连接本地服务。最后一条会写入测试库。

```sh
node skills/import.mjs test context
node skills/import.mjs test skills/example.json
node skills/import.mjs test skills/example.json --write
```

生产将 test 换成 prod，并配置 INTERVIEWS_PROD_URL、INTERVIEWS_PROD_INSTANCE、INTERVIEWS_PROD_KEY。实例 ID 和环境必须与服务匹配。每批最多 50 条，客户端默认预检，显式 --write 才提交。校验通过默认直接发布，开启审核后仅新导入题进入待审核列表。重复 externalId 内容有变化时返回冲突。

## 部署演示环境

在 Neon 创建 PostgreSQL 数据库，在 Render 新建 Docker Web Service 指向本仓库，健康检查使用 /actuator/health。配置以下环境变量，密钥放在托管平台的 Secret 设置中。

| 变量 | 配置 |
| --- | --- |
| DB_TYPE | postgresql |
| JDBC_URL | jdbc:postgresql://主机/库名?sslmode=require |
| DB_USER、DB_PASSWORD | 数据库凭据 |
| APP_ENV、INSTANCE_ID | prod 和唯一实例名 |
| ADMIN_EMAIL | 本人控制并可完成验证的管理员邮箱 |
| OTP_HMAC_SECRET | 随机长密钥，保持跨重启稳定 |
| MAIL_API_KEY、MAIL_FROM | Resend 密钥和已验证发件地址 |
| SERVER_SERVLET_SESSION_COOKIE_SECURE | HTTPS 环境设置 true |

平台提供 PORT 时自动使用。免费实例有休眠和存储限制，勿在临时文件系统上保存 SQLite 数据。部署后检查收件、注册、导入及重启持久化。该部署流程尚未在云端实测。

## 当前范围

- 题库按语言一次返回全部可见题目，适用于小型题库。前端过滤，随机练习由后端抽取。暂未实现大规模分页、在线编辑归档、完整审计和多实例会话。
- 双语题目使用翻译表，分类与知识点使用语言映射。增加语言需同步修改后端 locales、前端语言资源和编辑器，并回填历史译文。
- LeetCode 提供站内代码草稿和原站新标签页提交。草稿只存在当前页面内存，刷新后清空。没有启用 iframe 或站内执行代码。
- 管理员和 Agent 均可[随题提交图片](skills/question-images.md)，服务在题目事务中校验、转码和去重。已有题目可用 [review-question-images](skills/review-question-images/SKILL.md) 回查来源并补图。
- 生产开放前仍需实测 PostgreSQL、真实邮箱、代理限流及备份恢复。

### 维护已有分类

两个 Skill 都支持按分类盘点并维护。旧 API Key 可继续新增、盘点和预检。写入维护操作需在「管理 → API Keys」勾选维护权限后生成密钥，再配置对应环境的 KEY。启用审核时管理员在待审核列表批准或拒绝变更。

```sh
node skills/import.mjs test context
node skills/import.mjs test list:java
node skills/import.mjs test skills/changes.example.json
```

最后一条仅预检。按实际盘点结果准备变更文件并核对差异，追加 --write 后才执行。UPDATE 按字段修改，数组整体替换。DETACH 只移出所选分类，ARCHIVE 从所有分类隐藏，RESTORE 恢复展示。版本冲突需重新盘点。各题独立提交，批次中断时已完成的操作不会回滚。

### 小类筛选及维护

点击大类旁的箭头展开小类，支持多选，随机练习沿用筛选。管理员可以在「管理 → 创建小类」添加中英文名称，在题目详情的「调整小类」移动题目。每个大类默认有「综合」。移动不会重置掌握或个人排除状态。

```sh
node skills/import.mjs test list:java/collections
```

导入见 skills/example.json。每个父级对应一个小类。调整已有题时使用 skills/changes.example.json 的 UPDATE 格式，将 patch 设为 `{"subcategory":"collections"}`，revision 以实时盘点为准。

### 真实面经采集

可以把下面这段直接发给项目内的 Agent。

> 使用 skills/collect-real-interviews/SKILL.md，按 test 服务现有大类和小类搜集免登录可读的面试回忆，每个大类优先找 5 道。只接受候选人本人或面试官本人明确记录的提问。双语整理，标记小类、面经出处和答案依据，列出证据与缺口。只预检，不写库。

样例见 [双语题目和来源字段](skills/collect-real-interviews/references/example.json)。样例中的 spring/mvc 仅演示映射，实际以 context 返回的路径为准。先从仓库根目录执行以下命令。第一步仅做本地结构校验与标记，第二步访问服务预检。两步均不会写入题库。

```sh
node skills/collect-real-interviews/scripts/prepare.mjs raw.json ready.json
node skills/import.mjs test ready.json
```

来源记录分别标记 FIRST_HAND、INTERVIEWER 或 ANSWER_REFERENCE。详情页沿用来源链接展示标签，API 中保留原始标题、平台、定位和已知面试信息。来源是作者自述，采集时需核对原帖，脚本无法判断内容真伪。经明确授权后才能追加 --write。

### 卡码笔记和 GitHub 八股文采集

在 interviews 项目中直接发送下面任意一段。两个 Skill 都默认仅预检，不会自动把整理题视为真实面经。

> 使用 skills/collect-kamacoder-interviews/SKILL.md，从 https://notes.kamacoder.com/base/ 和站内 C++、Java、大模型面试题栏目收集问题。每个大类先找 5 道，按现有小类标记，给出双语答案、原文定位和技术依据。分类不确定先问我，只预检。

> 使用 skills/collect-github-interviews/SKILL.md，搜索 GitHub 公开的中英文八股仓库，按现有大类和小类查漏补缺。每个大类先找 5 道，提供原文件、提交和行号，跨仓库去重，只预检。

公开内容优先匿名读取。可选凭据放在本机 skills/.env，按实际认证方式只设置需要的变量。不要提交或分享这些值。

| 变量 | 何时使用 |
| --- | --- |
| KAMACODER_TOKEN | 确认站点支持 Bearer 后，运行卡码脚本时显式加 --bearer |
| KAMACODER_COOKIE | 确认有权使用该站会话时显式加 --cookie，仅提供本站必要字段 |
| INTERVIEWS_GITHUB_TOKEN | GitHub 公共 API 需要认证额度时显式加 --token，使用最小只读权限 |
| INTERVIEWS_TEST_KEY | 仅用于本地 Recall 服务预检和授权导入 |

卡码认证方式未实测，脚本不会尝试绕过登录或会员限制。使用 Node 22+ 与 Python 3，无需重启 Docker。详见 [卡码笔记](skills/collect-kamacoder-interviews/SKILL.md)、[GitHub](skills/collect-github-interviews/SKILL.md) 和 [共享入库约定](skills/study-workflow.md)。

### Agent 创建大类

使用 [示例文件](skills/category.example.json) 和现有 Agent Key，无需管理员会话。以下命令依次预检、写入、核对。

```sh
node skills/import.mjs test skills/category.example.json
node skills/import.mjs test skills/category.example.json --write
node skills/import.mjs test context
```

直接调用 `POST /api/v1/agent/categories?dryRun=true` 时设置 `Authorization: Bearer <API_KEY>` 和 `Content-Type: application/json`。直接请求体不包含 CLI 的 createCategory 包装层。

```json
{"environment":"test","instanceId":"local","slug":"jvm","labels":{"zh-CN":"Java 虚拟机","en":"JVM"}}
```

默认只预检，返回 WOULD_CREATE。显式指定 dryRun=false 才创建，返回 CREATED、slug、path，并生成 general 小类。写入要求 maintenance=true 且 reviewRequired=false。401 表示密钥无效，403 表示无维护权限或已开启审核，409 表示实例、环境不符或 slug 重复，400 表示 slug 格式错误，422 表示名称缺失或为空。
