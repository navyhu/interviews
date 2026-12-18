# Agent 创建大类

先执行 `node skills/import.mjs test context`。用中英文名称、slug 和已有题目对照。存在歧义时请用户选择已有大类或确认新建。只读任务不创建分类。新建前确认目标环境和用户授权，已明确授权时直接执行。

1. 以 skills/category.example.json 为模板，在单独文件中填写 createCategory.slug（1–64 个小写英文字母、数字或连字符）及 labels.zh-CN、labels.en。不要携带 parent 或其他操作。
2. 将下方 test 和文件路径替换为已确认的目标。运行 `node skills/import.mjs test skills/category.example.json` 预检。返回 WOULD_CREATE 不表示已写入。
3. 需要写入时，用 maintenance=true 的 Agent Key 在相同命令末尾追加 --write。审核开启时请管理员在管理页创建，不修改审核设置。无需获取管理员密码、Cookie 或 X-Interviews 请求头。
4. 看到 CREATED 后回读 context，新大类包含 general（综合）。按需要通过 createSubcategory 独立预检并创建具体小类，再导入题目。遇到 HTTP 409 时核对环境、实例及已有分类，不通过改名规避冲突。请求超时先回读确认创建结果。
