---
name: review-question-images
description: 回查 interviews 题库已有题目的原始来源，检查漏图并按原文位置补入中英文题干、答案和解析。适用于存量题目配图审查、指定分类补图或核对源图。
---

# 回查已有题目的配图

从仓库根目录运行 Node 22+。先读[随题提交图片](../question-images.md)。按用户指定环境和范围操作，未指定环境用 test。仅审查时只读和预检，明确要求补图时在授权范围内写入。

1. 运行 `node skills/import.mjs test context`，按实际分类运行 `node skills/import.mjs test list:java` 或 `list:java/collections`，替换环境和分类。全库按大类枚举，以 questionId 去重。跳过非 PUBLISHED 或 pendingChange 的记录并统计。
2. 按 item.sources[].url 和 item.leetcodeUrl 打开原文，核实锚点、标题和题意，遵循相应采集技能的来源访问规则。无出处、打不开、仅有目录或无法明确对应时标为未核实，不能计作无图。
3. 对照各语言三个 Markdown 字段，查看已有 asset: 图（GET /api/v1/assets/{id}），按实际内容去重。仅补缺少的图或语言，保留原引用、题意、格式和来源。按共享约定生成图片数据。不要重建题目。
4. 写入临时 JSON，根对象为 {"changes":[]}。每题一条，包含原 questionId、revision、所查 category、action 为 UPDATE 和 patch。patch 仅含 images 和 translations。translations 按语言只传改动字段的完整 Markdown，字段会整体替换。没有变化不发命令。
5. 运行 `node skills/import.mjs test changes.json` 核对 before/after，确认新增图片成为 asset: 引用、无其他变化。已授权且有维护权限时对同一文件加 --write。遇 409 重读并重新比对，禁止覆盖新版本。PENDING_REVIEW 单列，不代替管理员批准。
6. 重读已应用记录，核对版本、各语言位置、图片可读且无重复。汇报去重后的审查数、无图、已完整、拟补、实际补图题数和图片数、待审及未核实原因，列出相关 ID 和来源。不要把预检计入写入。
