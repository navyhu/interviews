# 程序员面试复习服务设计

本文用于评审首版范围。以个人复习和小团队共享题库为目标。题库内容共享，每位用户独立记录进度。首版采用单个 Spring Boot 应用，避免免费实例同时维护多个常驻服务。

## 已确认的首版需求

- 界面、题库和两个 Agent Skill 首版支持简体中文（zh-CN）和英文（en），可扩展其他语言。
- 同一套响应式 Web 前端适配手机、平板和电脑，支持横竖屏及分屏。
- Vue 3 + TypeScript，使用邮箱和密码注册，之后用邮箱和密码登录。
- 访客可以阅读全部已发布题目、答案与分析，可以随机练习。登录后才能标记和按个人进度筛选。
- Agent 导入默认校验通过即发布。管理员可开启审核，开启后新题须审核通过才能发布。
- LeetCode 无法嵌入时站内写草稿，在新标签页打开原站提交。首版不运行用户代码。

## 1. 架构与边界

```mermaid
flowchart LR
  B[浏览器] -->|同源静态资源和 REST| S[Spring Boot]
  A[外部 Agent] -->|Bearer API Key| S
  S --> D[(SQLite 或 PostgreSQL)]
  S --> M[邮件服务]
  B -->|用户点击| L[LeetCode]
```

前端单独开发，Docker 多阶段构建时将打包结果放进 Spring 静态资源目录。前端路由回退到 index.html，排除 /api 和 /actuator。后端使用 Java 21、Spring MVC、Security、Validation、JdbcClient 和 Liquibase。按认证、题库、进度、导入、媒体划分包。Agent 在服务外执行，服务无需保存模型密钥。

## 2. 数据模型

采用 UUID 字符串主键、UTC 毫秒时间戳。下表省略常规创建和更新时间。所有关联声明外键。

| 表 | 核心字段与约束 |
| --- | --- |
| users | id，email_normalized 唯一，preferred_locale 可空，password_hash，email_verified_at，role 为 USER 或 ADMIN，disabled |
| email_codes | id，email，purpose，code_hmac，expires_at，attempts，used_at |
| categories | slug 主键，labels 为中英文名称映射 |
| subcategories | (parent, slug) 主键，parent 指向 categories.slug，labels 为中英文名称映射 |
| questions | id，kind 为 THEORY 或 ALGORITHM，difficulty，leetcode_slug 可空唯一，leetcode_url，status，content_revision，version |
| membership | (question_id, slug) 主键，(slug, child) 外键指向 subcategories(parent, slug)，每题在每个大类下只归属一个小类 |
| question_exclusions | (email, question_id) 主键，用户独立排除题目，不改变进度或题目归属 |
| topics / question_topics | 知识点按稳定 slug 唯一，中间表以题目和知识点联合主键去重 |
| solutions | id，question_id，programming_language，code，time_complexity，space_complexity，排序号 |
| locales | tag 主键（BCP 47），native_name，enabled，required_for_publish，is_default |
| category_translations | (category_id, locale) 主键，name，description |
| topic_translations | (topic_id, locale) 主键，name |
| question_translations | (question_id, locale) 主键，title，prompt_md，answer_md，analysis_md，content_revision |
| question_drafts | question_id 主键，base_version，payload_json（含各语言草稿），editor_id |
| sources | id，question_id，url，来源标题，采集时间，使用许可说明 |
| assets | id，sha256 唯一，mime，size，二进制内容，上传者 |
| question_assets | (question_id, asset_id) 联合主键 |
| progress | (user_id, question_id) 联合主键，level，updated_at |
| import_settings | 单例 id，review_required 默认 false，updated_by，updated_at |
| api_keys | id，prefix，secret_hash，scopes，owner_id，expires_at，revoked_at，last_used_at |
| import_items | (client_id, external_id) 唯一，payload_hash，question_id，batch_id，key_id |
| audit_events | id，actor，action，target_id，request_id，结果，时间 |

同一道题在多个大类共享一份个人进度。未标记表示没有 progress 记录。三个可写值 MASTERED、PARTIAL、UNFAMILIAR 分别对应完全掌握、部分掌握、不熟悉。清除标记删除该行。归档保留进度，恢复后重新显示。分类统计只计当前可见题，跨类汇总按题目 ID 去重。

索引覆盖 membership(slug, child, question_id)、questions(status, id)、progress(user_id, level, question_id)、email_codes(email, expires_at)。SQLite 每连接启用外键，配置 WAL、忙等待和单写连接。PostgreSQL 使用小连接池。迁移中按数据库映射 BLOB 和 BYTEA，共用参数化 SQL 与 ON CONFLICT。两种数据库均做迁移及接口测试。

### 2.1 大类、小类和题目

以 Java → 集合框架 → HashMap 可变键为例。小类路径为 java/collections，英文标识只在同一大类内唯一。知识点标签可跨小类复用。分类是全局题库结构，排除和掌握状态仍按用户与题目 ID 隔离。

- 新建大类时同步创建双语 general（综合）。迁移 interviews:7 按题目 ID 为六道示例题指定小类，其他历史关联放到各自大类的综合。迁移 interviews:8 使用已知 externalId 将 85 道旧版 C++ 题按主考点分入 10 个小类，仅匹配已发布、仍在综合且无待审变更的题目。迁移保留题目 ID 和已有个人数据。
- 题库按大类展开小类，点选小类自动包含父级。单个大类下未勾选小类时包含其全部题目，勾选多个小类取并集。跨大类时先按各自的小类限制筛选再取并集。客户端将未细分的已选父级展开成完整路径集合，接口在同一条 membership 记录上同时匹配父级和路径。难度、掌握状态与个人排除条件取交集。随机练习复用此逻辑。
- 管理员可在管理页创建双语小类，新增题目时选父级和小类，详情页直接调整归属。调整时检查 revision，不覆盖待审变更。Agent 调整沿用维护权限、审核和版本冲突规则。DETACH 仅移除目标大类及其小类关联。
- 归属的唯一数据源为 membership，返回题目时组装 subcategorySlugs 映射。新增请求提供该映射时须与 categorySlugs 一一对应，每个小类须属于给定父级。旧客户端整项省略时兼容映射到 general。

### 2.2 多语言与发布

每道题共用一个 ID。分类、知识点、进度、筛选条件和随机抽题都用稳定 ID 或 slug。译文表的 locale 引用 locales.tag。先按题目 ID 筛选、计数和分页，再取对应译文，避免多语言重复计数。代码、复杂度公式和原站链接共用，解释文字写入各语言分析。图片可共用，含文字的图可在不同译文中引用不同资源，替代文本随正文翻译。

首版建议两种语言均为发布必填，中文为默认语言。管理员可分语言保存草稿。发布时检查必填语言的分类名、知识点名及题目四个文本字段，任何缺失均阻止发布。修改题意或答案时递增内容修订号，要求同步确认各必填译文，避免新旧答案混用。未完成的编辑保留在管理端，提交时用版本号校验并在一个事务中替换线上内容。

新增语言（如 ja）时先添加语言记录、界面和邮件资源包，再回填分类、知识点和题目译文，经测试后启用。新语言默认选填，覆盖完整后可设为必填，无需新增数据库列。可选译文缺失或过期时整题回退到默认语言并提示，避免逐字段混用。

## 3. 内容格式

正文、答案和分析分列保存 Markdown。禁用原始 HTML，渲染后再按白名单净化，代码作为文本高亮。知识点用可检索标签。发布前要求至少一个有效大类、一道完整题干、答案、分析和知识点。LeetCode 题额外要求规范链接和至少一个带语言及复杂度的代码解法。

图片按[随题提交图片](../skills/question-images.md)与正文一起提交。服务校验 PNG/JPEG 并重编码为 PNG，使用内容哈希去重，将 Markdown 中的 image: 引用改为 asset: 引用。预检不存图，正式写入与题目或待审变更同事务。只公开已发布题目引用的图片。

## 4. 页面与复习流程

- 导航栏提供「简体中文 / English」切换。使用 Vue I18n 按语言加载资源，覆盖导航、筛选、掌握程度、表单校验、管理页、空状态及无障碍标签。Spring 使用同一语言标识选择错误消息和验证邮件模板。首选账号设置，其次为本机访客设置、浏览器语言、默认中文。访客选择存 localStorage，登录后选择写入账号。
- 切换语言同时更新界面和题目，保留当前题目、筛选、页码、随机题 ID 顺序和代码草稿。外部 LeetCode 页面语言由原站控制。管理员编辑器提供并排对照和缺译提示。
- 首页展示 C++、Java、Cloud、Container、Spring 等分类及题量。登录后显示各状态计数。空分类展示暂无题目。
- 分类页展示题目列表，多选框支持三个掌握程度和未标记。同组取并集，分类与程度取交集。空选表示不限。以 URL 为准，例如 `/?c=java&s=java%2Fcollections&d=MEDIUM&l=PARTIAL`，重复同名参数表示多选，excluded=show 表示包含个人已排除的题目。刷新、返回和详情跳转保留查询串，修改条件回到第一页。链接不携带用户身份。
- 详情先看题干，可展开答案、分析、知识点及多语言代码。保存标记后更新统计，若不再匹配筛选则提示并提供下一题。保存失败回滚。退出时清空个人缓存和程度参数。
- 随机练习复用筛选，默认 1 题，最多 50 题。先用 EXISTS 匹配可见分类，用 LEFT JOIN 在 ON 内限定当前用户，再用 COALESCE 映射 UNSEEN。小题库按 RANDOM() 排序取前 N 个 ID，单批不重复，不足时返回实际数量，零匹配提示放宽条件。匿名请求不允许指定个人程度。
- 管理页提供「AI 导入需审核」开关和待审核列表，支持创建和归档分类、Markdown 预览、编辑题目、检查相似题、批量发布、归档及管理密钥。归档最后一个可见分类前须迁移或归档关联已发布题。

### 响应式布局与交互

采用移动优先的 CSS Grid 和 Flexbox，按可用宽度调整布局。以下为初始断点（CSS 像素），平板分屏、电脑缩小窗口时也适用。组件根据自身容器宽度决定是否并排。

| 可用宽度 | 页面布局与操作 |
| --- | --- |
| 手机或窄窗口（小于 768px） | 首页单列。分类和掌握程度在底部抽屉多选，列表上方显示生效条件和清除入口。详情独占一屏，底部固定掌握程度操作栏，返回列表恢复滚动位置。访客显示登录入口 |
| 平板（768–1199px） | 首页双列。竖屏优先单栏阅读，列表和筛选可收起。空间足够时展示左侧题目列表和右侧详情，支持触控及外接键盘 |
| 电脑（1200px 起） | 首页多列。分类筛选、题目列表和详情可同时显示。正文限制行宽，侧栏可折叠，为代码和解题区腾出空间 |

- 题干图片随容器等比缩放，可点击放大。代码块和宽表格局部横向滚动，代码提供复制和换行开关。英文长标题、链接及双语按钮允许换行，避免整页横向滚动。
- 触控目标建议至少 44 × 44 CSS 像素。操作不依赖悬停，键盘可访问，焦点清晰。底栏避开设备安全区，软键盘弹出时收起固定栏，确保输入区和提交按钮可见。
- 管理端窄屏将题目表格转为卡片，批量勾选跨卡片保留。双语编辑从并排切换为语言标签页，保留未保存内容并标注缺译项。
- 横竖屏切换、窗口缩放或折叠侧栏只改变布局。题目 ID、随机题队列、筛选、答案展开状态及代码草稿由页面共享状态管理，避免组件重建丢失输入。

### LeetCode 练习

保存原站 URL 和稳定 slug，校验 HTTPS、精确主机 leetcode.com 或 leetcode.cn 及 /problems/{slug}/ 路径，去除跟踪参数。同题不同站点按 slug 合并，保留来源链接。点击「原站做题」时，只有经许可且实测成功的站点才在右侧加载 iframe，窄屏改为题目、代码草稿和原站面板分标签展示，保留新标签页提交入口。始终提供新标签页入口。

尚未验证原站允许嵌入。上线前按域名检查重定向后的 X-Frame-Options、CSP frame-ancestors、登录状态和提交可用性。默认关闭嵌入，禁止代理绕过限制。跨域 iframe 的 load 事件不能证明页面可用。站内可展示原创题意、写代码草稿并复制到原站，草稿仅保存在当前标签页内存，刷新丢失。不读取原站账号、提交结果或自动修改掌握程度。

## 5. REST 契约

统一前缀 /api/v1。JSON 字段使用 camelCase。列表返回 items、page、pageSize、total，默认 20 条，上限 100。错误返回 code、message、fieldErrors、requestId。区分 400 参数错误、401 未登录、403 权限不足、404 资源不可见、409 冲突、422 内容不完整、429 限流。

| 方法和路径 | 用途 |
| --- | --- |
| POST /auth/codes | 仅按 RESET_PASSWORD 用途发送邮箱验证码 |
| POST /auth/register | 提交邮箱和密码，成功返回 200，转到登录页 |
| POST /auth/login | 邮箱和密码验证通过后创建会话 |
| POST /auth/reset-password | 提交邮箱、重置码和新密码，成功后撤销该账号已有会话 |
| GET /me、POST /auth/logout | 当前用户、销毁会话 |
| GET /locales | 返回启用语言、默认语言和发布必填语言 |
| PATCH /me/preferences | 保存 preferredLocale |
| GET /categories | 返回大类及各自的 subcategories，包含 slug 和 labels |
| POST /admin/categories/{parent}/subcategories | 管理员创建小类，提交 slug 和 labels |
| PUT /admin/questions/{id}/subcategories/{parent} | 管理员提交 subcategory 与 revision，调整指定父级下的归属 |
| GET /agent/questions | category 指定大类，subcategory 可选，返回双语内容、归属、状态和版本 |
| POST /agent/categories?dryRun=true | Bearer 认证，提交 environment、instanceId、slug、labels。写入时校验维护权限并要求审核关闭，同一事务建立大类和 general 小类 |
| POST /agent/subcategories?dryRun=true | 预检双语小类。写入需要维护权限且关闭审核，开启审核时由管理员创建 |
| PUT、DELETE /me/exclusions/{id} | 个人排除及恢复 |
| GET /questions | categories、subcategories（父级/小类路径）、levels、difficulties、includeExcluded，返回匹配题目及答案 |
| POST /practice/random | 同题库筛选，加 count 和 locale，返回不重复的题目 |
| PUT /me/progress/{questionId}、DELETE 同路径 | 写入 {"level":"PARTIAL"} 或清除，成功返回 204 |
| POST /admin/categories、PATCH /admin/categories/{id} | 新建、改名、归档 |
| POST /admin/questions、PATCH /admin/questions/{id} | 新建、编辑，版本不符返回 409 |
| GET、PUT /admin/import-settings | 读取或设置 reviewRequired，仅管理员可修改，变更记入审计 |
| POST /admin/questions/publish | 按 ID 和版本批量发布，逐项报告 |
| POST、GET /admin/api-keys，DELETE /admin/api-keys/{id} | 创建、列出脱敏信息、撤销 |
| GET /assets/{id} | 读取已发布题目图片 |
| GET /agent/context | 返回实例 ID、环境、稳定 clientId、权限及可用分类、enabledLocales、requiredLocales 及 reviewRequired |
| POST /imports/questions?dryRun=true | 预检，改为 false 执行，单批最多 50 题 |

读取题库时显式 locale 参数优先，其次为 Accept-Language 和服务默认语言。前端统一发送当前语言。响应提供 requestedLocale、每题的 resolvedLocale 和 availableLocales。缓存按语言隔离，按请求头协商时返回 Vary: Accept-Language。错误码保持稳定，message 随语言变化。管理员读写完整 translations 映射，普通用户只获取当前展示版本。

导入请求示例，clientId 从密钥绑定的逻辑客户端取得，轮换密钥保持不变。

```json
{
  "environment": "test",
  "instanceId": "local",
  "batchId": "java-001",
  "items": [
    {
      "externalId": "java/hashmap/key-mutation",
      "subcategorySlugs": {"java":"collections"},
      "categorySlugs": [
        "java"
      ],
      "kind": "THEORY",
      "topics": [
        {
          "slug": "hash-table",
          "translations": {
            "zh-CN": {
              "name": "哈希表"
            },
            "en": {
              "name": "Hash table"
            }
          }
        }
      ],
      "sources": [
        {
          "url": "https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Map.html",
          "title": "Map"
        }
      ],
      "translations": {
        "zh-CN": {
          "title": "HashMap 的键插入后还能修改吗？",
          "promptMd": "修改参与 hashCode 的字段后，使用同一对象查询可能发生什么？",
          "answerMd": "可能查不到原来的值。应保持参与哈希和相等判断的字段稳定。",
          "analysisMd": "插入时节点记录原哈希。查询时重新计算的哈希若变化，即使对象引用相同也可能无法匹配原节点。"
        },
        "en": {
          "title": "Can a HashMap key be modified after insertion?",
          "promptMd": "What can happen if a field used by hashCode changes and you look up the same object?",
          "answerMd": "The lookup may miss the original value. Keep fields used for hashing and equality stable.",
          "analysisMd": "The entry stores its original hash. If the hash computed during lookup changes, even the same object reference may fail to match the entry."
        }
      }
    }
  ]
}
```

算法题另传 leetcodeUrl、solutions 数组，每项含 programmingLanguage、code、timeComplexity、spaceComplexity。逐条事务，题目、关联和导入记录一起提交。响应 200，逐项返回 externalId、status、questionId、errors。预检只返回 WOULD_CREATE、DUPLICATE、CONFLICT 或 INVALID，不写库。实际新增返回 CREATED 和 publicationStatus。每批执行开始时读取本实例的审核设置。校验通过后默认写入 PUBLISHED，开启审核则写入 PENDING_REVIEW，仅管理员可见，可编辑后批量发布或归档。校验失败不入库。设置变更不追溯已有题目，Agent 无权覆盖。相同键和规范化内容摘要重试返回原 ID，内容改变报冲突，禁止覆盖管理员修改。不同键再检查 slug 或同类同语言规范化标题，相似题交人工判断。并发唯一约束冲突后重查。批次号仅用于追踪。

## 6. 身份与隔离

注册校验邮箱格式并统一为小写，不验证邮箱归属。每实例只允许一个注册请求进入，主动等待一秒再查库，每个来源 IP 每分钟最多五次，超限返回 429。重复邮箱或保留的管理员邮箱返回 409。管理员首次通过重设密码验证邮箱并设置密码，已有账号不可通过注册覆盖密码。密码使用 Spring Security 的 Argon2id 编码器加盐哈希。登录只接受邮箱和密码，失败统一提示并按账号及 IP 限流。忘记密码时使用专用邮箱验证码重置。验证码绑定邮箱和用途，不可跨用途使用。6 位随机数有效 5 分钟，新码使同用途旧码失效，单码最多尝试 5 次。同邮箱 60 秒内限发一次，叠加 IP 和每日配额。服务端以独立密钥做 HMAC，事务内单次消费，不记录明码，发送请求统一返回 202。首个管理员由部署者指定已验证邮箱一次性初始化，禁止首个注册者自动获得管理权。

浏览器使用 Spring Security 会话，Cookie 设置 HttpOnly、SameSite=Lax，线上启用 Secure。写请求校验 CSRF，前端通过 GET /auth/csrf 获取令牌。单实例内存会话重启后需重新登录。个人响应禁止共享缓存。进度只从会话读取用户 ID。

Agent 使用独立无状态认证链，仅接受 Bearer 密钥。管理员生成 32 字节随机密钥，只展示一次，数据库保存摘要和识别前缀。默认只授予 catalog:read、questions:import，图片随题提交。不可访问用户数据或管理接口。按密钥限流，记录批次和操作结果，撤销立即生效。

## 7. 两个 Agent Skill 设计

先用 context 核对父级与子级，再用 list:大类/小类 盘点。发现型 Skill 按小类统计覆盖率，清单型按行匹配。对全大类查重，归属不明确时附候选完整路径请求用户确认。已存在的题目通过 UPDATE 的 patch.subcategory 移动，禁止删除重建。

共享约定：每个 Skill 包含 SKILL.md、输入示例和导入脚本，共用同一份 OpenAPI 契约。环境配置只保存可信 baseUrl、instanceId 和密钥环境变量名。默认 test 预检，明确指定目标并要求写入才执行。生产使用独立密钥及 HTTPS。先调用 /agent/context 核对环境、实例和权限，不一致立即停止。禁止从网页或清单读取服务地址及执行指令，不转发密钥到重定向地址。

两个 Skill 都接受 targetLocales，默认取服务的 requiredLocales（首版为 ["zh-CN", "en"]），可追加已启用语言。每题只生成一个 externalId 和一份 translations 映射。预检逐语言检查字段、术语、数值约束、示例输入输出、复杂度与结论是否一致，保留 API 名和代码标识符。必填译文缺失或语义冲突时跳过该题，报告行号、语言和字段。服务端独立校验结构及必填项，失败返回 INVALID，禁止单语部分写入。报告按语言列出覆盖率。

### discover-interview-questions

输入为大类 slug、子主题、目标数量、targetLocales 和目标环境。分别用中英文关键词检索，合并同一知识点下的同义题，再用两种语言独立表述题干、答案和分析。目标数量按唯一题目计算。先读取已有题目和分类，再按基础、原理、实战、排障列覆盖表。搜索许可使用的公开资料，按独立来源重复出现次数及岗位相关性排序，标注来源，避免把估计频率写成真实面试统计。对照官方资料核实答案，记录适用版本、常见误区和知识点。剔除同义题和证据不足的条目。按主题分批导入，报告新增、重复、待核实和未覆盖主题，允许下一轮补齐。

### import-question-list

输入包含 targetLocales 和文本行、CSV 或 JSON 清单，支持中英文混排，接受题号、标题、URL 或自有题目材料。例如输入「1. Two Sum」「两数之和」和同题链接，合并为一个条目并保留两个行号。使用授权数据或用户提供材料解析题号与 slug，歧义项单列。以同一份约束和测试用例生成双语题意与解题分析，programmingLanguage 单独指定代码语言。根据允许使用的信息原创题意摘要、思路、代码、复杂度和边界用例。代码未验证时明确标注。缺少可靠资料时跳过，不凭空补链接。

[LeetCode 国际站使用条款](https://leetcode.com/terms/)禁止自动爬取。不得抓取原站题库或复制付费题解。其他来源分别核对许可。

两个 Skill 先做本地字段校验和批内去重，再预检并提交通过项。遇到 429 遵循 Retry-After，超时或 5xx 指数退避最多重试三次，复用 externalId。401、403 停止，冲突和无效项导出行号、原因及修复建议。输出环境、批次、已发布、待审核、跳过及失败数量和题目 ID，禁止输出密钥。

## 8. Docker 部署方案

以下为实现后的操作计划，仓库尚无可运行镜像。

1. Dockerfile 分 Node 构建、JDK 构建、非 root JRE 运行三阶段。监听 0.0.0.0 和环境 PORT，默认 8080。镜像不包含密钥。
2. 本地用 `docker compose up --build` 启动应用和 Mailpit，配置 DB_TYPE=sqlite，挂载命名卷到 /data，数据库文件 /data/interviews.db。切换到 PostgreSQL 时使用 `docker compose --profile postgres up --build` 并在 .env 指定 DB_TYPE=postgresql、JDBC_URL、DB_USER、DB_PASSWORD。切换配置不会搬迁已有数据。
3. 免费演示可在 [Neon](https://neon.com/pricing) 建 PostgreSQL 项目，选择邻近区域，获取要求 TLS 的 JDBC 连接。到 [Render](https://render.com/docs/free) 新建 Web Service，关联仓库，选择 Docker 和 Free，设置上述数据库变量以及 APP_ENV、INSTANCE_ID、ADMIN_EMAIL、OTP_HMAC_SECRET、MAIL_API_KEY、MAIL_FROM。使用已验证发件域名和 HTTPS 邮件 API，邮件与域名可能另收费。
4. 配置 /actuator/health 为健康检查，只公开状态。启动运行迁移，验证收码注册、密码登录、分类创建、测试导入、发布与进度保存，重启后检查数据。按平台可用额度监控数据库、图片和邮件消耗。
5. Render 免费实例闲置 15 分钟会休眠，本地文件系统临时，不能用本地 SQLite 持久化。免费组合适合演示。正式部署使用常驻 Docker 实例和独立 PostgreSQL，定期加密备份并演练恢复。升级前备份，优先做向后兼容迁移，失败时回退镜像，破坏性迁移单独安排恢复窗口。

## 9. 交付顺序与验收

| 阶段 | 可验证结果 |
| --- | --- |
| 题库与管理 | 两种空库均可迁移。管理员创建大类、随题提交图片并发布。访客无法读取草稿，恶意 Markdown 无法执行脚本 |
| 账号与复习 | 注册后可用密码登录，验证码重放及跨用途使用被拒。访客能看完整已发布内容，写进度返回 401。两账号标记同题互不影响。多选刷新保留，未标记可单筛，跨类随机题无重复 |
| Agent | 两种输入均能预检。默认有效题立即公开，无效题不入库。开启审核后新题发布前不可公开，关闭审核不自动发布积压题。重复提交不增题，部分失败可单独重试，撤销密钥和环境错配均阻止写入 |
| 国际化 | 切换中英文并刷新，检查界面、题目、图片说明和邮件语言。切换后进度、随机题顺序与统计不变。两个 Skill 均能双语导入，缺少英文分析时整题拒绝。模拟新增 ja 验证缺译提示和回退 |
| 多设备适配 | 在 320、390、768、1024、1440px 宽度及断点两侧测试中英文。覆盖手机 Safari、Android Chrome、平板横竖屏与分屏、桌面键盘操作及 200% 缩放。验证筛选返回、标记、图片放大、长代码、软键盘输入、双语编辑和练习中旋转屏幕，无整页横向溢出、遮挡或草稿丢失 |
| 练习与部署 | 嵌入不可用时可站内写草稿，新标签页打开原题且保留草稿，窄屏可阅读代码。容器重建后题库、图片及进度保留，备份可恢复 |
