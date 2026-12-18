# 中英文面经检索

把具体小类放入搜索词。例如 `site:nowcoder.com/discuss "一面" "虚函数" 复盘`、`site:geeksforgeeks.org/interview-experiences "Spring Boot" "I was asked"`、`site:reddit.com/r/kubernetes "my interview" "pod"`。可补充个人博客及公开的第一人称复盘。公开可读性和正文证据逐页检查，同站其他页面不能自动视作可用。

| 大类 | 中文及英文检索线索 | 归类注意事项 |
| --- | --- | --- |
| C++ | 研发二面、对象生命周期、C++ interview experience、RAII | 语言容器归 STL |
| Java | 后端一面、集合、concurrency interview | GC 日志调优优先 JVM |
| Spring | 事务失效、Spring proxy、dependency injection | 区分核心框架与自动配置 |
| Spring Boot | 自动配置、starter、actuator interview | 仅使用 Boot 的项目不等于问了 Boot |
| JVM | Full GC、OOM 排查、JVM tuning | 核实 JDK 版本 |
| Cloud | 云架构面试、AWS Azure GCP cloud engineer onsite | 以被考查的云服务为准 |
| Kubernetes | 平台工程、SRE interview、pod scheduling | 单容器问题另归 Container |
| Container | Docker 网络、image layers、Linux namespaces | 排除 Spring 容器 |
| Elasticsearch | 搜索研发、Lucene、shard interview | 确认 ES 含义 |
| OIDC | SSO、ID token、identity engineer interview | 身份认证流程 |
| OAuth 2.0 | 授权码、PKCE、authorization server interview | 资源访问授权 |
| AI Agent | 智能体面经、tool calling interview | 工具选择、记忆、决策 |
| Agentic Workflow | 编排、workflow recovery、agent orchestration | 多步状态、重试、补偿 |
| RAG | 检索增强、RAG interview、reranking | 具体检索与生成链路 |
| AI Model | 算法岗面经、LLM inference、training interview | 训练和推理机制 |
| Database | 数据库内核面经、SQL interview experience | 核实方言和隔离条件 |
| LDAP | 目录服务、IAM engineer interview、LDAP bind | AD 经历本身不证明 LDAP 被考查 |
| LeetCode | 手撕、coding round、onsite follow-up | 平台题号不能代替实际面经凭证 |

拒收例子：某人“准备了线程池但面试没问”、面试结束后网友推荐的题目、标题称“面试必考”却没有面试过程的文章。只记载“做了两道数组题”的面经不能推断具体题号。
