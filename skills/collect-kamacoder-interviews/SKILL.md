---
name: collect-kamacoder-interviews
description: 从卡码笔记 notes.kamacoder.com 的计算机基础、语言、AI、八股文及面试题栏目按章提取可核实的问题，映射 Recall 大类与小类，保留原文出处并生成双语答案。用于指定卡码笔记来源的采集，不自动视作亲历面经。
---

# 卡码笔记采集

在 interviews 仓库根目录运行，依赖 Node 22+ 和 Python 3。先读 [分类、校验与入库约定](../study-workflow.md)。默认只整理和预检。

## 发现栏目和题目

1. 从用户指定页面开始，未指定时执行 `node skills/collect-kamacoder-interviews/scripts/read.mjs /base/`。读取 links 中实际出现的目录和文章。当前可见栏目包括 /cpp/、/java/、/go/、/python/、/llm/、/interview/cpp/、/interview/java/、/interview/llm/。按当前目录实况选择，不能假定每个页面都可以访问。
2. 按请求范围逐篇核实。例如 `node skills/collect-kamacoder-interviews/scripts/read.mjs /base/process-vs-thread.html`。脚本一次只读一页，输出可见的栏目路径、标题、锚点和候选问句。按规范链接去重，跳过广告、评论、纯目录和重复导航。勿将返回的所有标题计入题量。
3. 用可用的网页阅读工具打开实际文章，或阅读用户提供的获准文档，确认正文确有该问题及上下文。不要只从目录、标题或搜索摘要补写“原题”。requiresReview 为真时需人工核对，登录提示、权限限制、正文不可见或动态渲染失败时停止该页并列为未核实。不要从页面源码、缓存或其他入口还原隐藏内容。
4. 按语义映射分类。如“计算机基础 → 数据库 → 索引”对应服务的数据库及索引小类。C++ STL 与 Docker Container 分开。记录上游完整路径，不把网站栏目名直接当作服务 slug。
5. 每题的来源字段使用以下结构，替换成真实已读文章和标题。锚点只用页面实际存在的值。

```json
{"sourceType":"COMMUNITY","sourcePlatform":"KamaCoder","title":"文章标题","url":"https://notes.kamacoder.com/base/process-vs-thread.html","locator":"计算机基础 / 操作系统 / 进程与线程 / 已核实的小节或题号"}
```

## 可选登录

默认匿名。若公开页不足，仅在用户确认站点允许自动读取、本人有相应授权且认证方式已知时，在命令末尾显式加 `--bearer`（KAMACODER_TOKEN）或 `--cookie`（KAMACODER_COOKIE）。仅使用本机 skills/.env 或环境变量。前者传裸 token，后者为仅含该站必要会话字段的 Cookie 请求头值。不要把值放在命令行、提示词或日志中。两种方式是可选 HTTP 传输方式，未经站点确认，不保证适用于其登录流程。

脚本限制 HTTPS 主机和内容路径，不跟随重定向。遇到 401、403、登录跳转、验证码、订阅提示或限流即停止，允许用户提供有权使用的导出文件。不索取密码，不绕过访问控制。凭据只能用于授权访问，不能据此复制付费资料。
