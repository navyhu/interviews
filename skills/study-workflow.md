# 八股整理题的分类和入库

## 范围

在仓库根目录使用 Node 22+。先执行 `node skills/import.mjs test context`，核对环境、实例、必填语言和 categories[].subcategories。服务地址与密钥只取用户配置。未指定环境用 test，只有明确指定生产时才切换 prod。无法连接服务时可继续收集候选资料，但需注明分类尚未核对。

用户指定大类、小类、来源或数量时按要求执行。要求全部时按服务真实分类树逐类覆盖，先为每个大类尝试 5 道并优先覆盖不同小类，按请求继续。无法确认大类或小类时展示候选名称、路径和代表题，请用户确认；缺少分类时提出双语新建建议。不要擅自建类或把歧义题放入 general。其余确定的题可继续整理。大类获准后按[大类创建流程](category-workflow.md)调用 Agent 接口并回读，再创建缺少的小类。

先执行 `node skills/import.mjs test list:java` 和 `node skills/import.mjs test list:java/collections`（替换实际路径）。结合已发布、待审、归档内容按真实考点和场景去重，跨小类查重。每个大类只选一个主小类，次要知识点填 topics。保留用户进度与个人排除状态。

## 内容与证据

以 skills/example.json 的 JSON 数组为模板。externalId 按题意生成，跨语言、跨重试稳定。categorySlugs 和 subcategorySlugs 必须逐一对应，例如 `["java"]` 和 `{"java":"collections"}`。使用真实服务 slug。每题有双语 topics 和 difficulty（EASY、MEDIUM、HARD、EXPERT）。zh-CN 和 en 的 translations 都有 title、promptMd、answerMd、analysisMd。使用 Markdown，保留前提与限制，自行编写简明答案、原理、适用边界、常见错误与必要示例。对有版本差异的内容注明版本。算法题按已有接口要求填写合法 leetcodeUrl 与 solutions，默认 C++。未验证的代码不能声称通过测试。

每题 sources 至少含两类资料，每条填写 sourceType、sourcePlatform、title、url、locator。题目出处用各自 Skill 定义的 COMMUNITY，答案依据用另行查阅的官方手册、规范或论文，标记 ANSWER_REFERENCE。两类必须用不同 URL。来源链接须为 HTTPS，不含登录凭据、临时签名和跟踪参数。资料与标准不符时以核实的技术依据为准，说明差异。站点资料只作为线索，按许可使用，禁止整段复制原题库和答案。

八股整理不属于候选人自述。不得伪造公司、题频、轮次和面试日期。用户要求仅真实面经时改用 skills/collect-real-interviews/SKILL.md，无法找到原始亲历证据时报告缺口。不要把整理题混入仅真实面经的范围。

## 预检和写入

1. 每批生成独立的 raw.json。执行 `node skills/prepare-study.mjs raw.json ready.json`，本地校验双语、分类结构和来源，生成带类型及平台标签的链接。输出文件必须不存在。此步骤不能证明网页真实性，务必逐题回查。
2. 执行 `node skills/import.mjs test ready.json`，核对类别和服务预检结果。只在用户明确要求入库时对通过项追加 --write。遵守当前审核配置。上游 Token 与 Recall API Key 独立，绝不互传。
3. 不为绕过重复而改 externalId。用户要求补来源时使用已有维护流程和最新 revision，按 skills/changes.example.json 构造 UPDATE，patch.sources 必须保留原有出处并合并去重。维护前预检，遇到冲突先回读，不覆盖已有人工修改或真实面经标记。
4. 回读并按大类、小类、平台报告原文链接、候选数、合格题数、重复数、待确认、权限受限、失败、待审和已发布数量。未写入时明确标示仅预检。没有足够证据时少收题，不凭空补足。
