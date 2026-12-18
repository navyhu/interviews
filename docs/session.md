# Recall 会话交接 · 2026-12-18

在 interviews 仓库继续工作。用户使用中文。先读 README.md、git status 和 git diff，设计目标见 docs/design.md，以实际代码为准。当前基线 adec767，最新难度筛选和个人排除功能已部署、未提交，新增文件 web/difficulties.ts 也需保留。

## 当前服务

- Vue 3 + TypeScript + Vue I18n，Spring Boot / Java 21，Liquibase，Docker Compose 默认 SQLite 命名卷。PostgreSQL 配置已有，未实际验证。勿删除数据卷。
- 上次验证本机 http://localhost:8080 和局域网 http://192.168.0.104:8080，健康接口 /actuator/health。根目录 .env 管理 LAN_IP、ADMIN_EMAIL、Resend 等，变更后用 docker compose up -d --no-build。管理员按单一邮箱识别。Resend 测试发件地址只允许发给账号邮箱，真实投递未确认。Mailpit 仅本机 8025。
- Docker Hub 拉取曾超时。本机备用构建流程为下列命令，依赖未入库的 .tools（JDK 21、Maven 和运行镜像 Dockerfile）。正常环境参见 README。

```sh
(cd web && npm run build) &&
sh .tools/build -o package &&
cp target/interviews-1.0.jar .tools/runtime/app.jar &&
docker build -t interviews-app .tools/runtime &&
docker compose up -d --no-build app
```

## 最新进度

- 双语响应式题库、邮箱注册和密码登录、个人掌握程度、随机练习、管理和审核。LeetCode 支持多语言解法，优先 C++，站内草稿、新标签页提交。
- 难度多选 EASY / MEDIUM / HARD / EXPERT / UNRATED，支持分类及掌握程度组合、刷新保留。个人排除独立于掌握程度，按用户和题目保存，默认隐藏，可取消隐藏或恢复。题库与随机练习均生效。迁移 interviews:6。上次验证 4 项集成测试通过，Chrome 模拟登录验证筛选、排除、刷新及恢复，服务健康。
- skills/.env 独立存放 Agent 密钥，不打印、不提交。两个 Skill 共用 skills/import.mjs。先运行 node skills/import.mjs test context 和 list:分类标识。默认预检，明确授权后才加 --write。维护需专用权限，支持修改、移出分类、归档及恢复。分类不确定先请用户确认。
- docs/interview-prompts.html 提供 17 类独立提示词。4560 是规划目标，未批量执行，上次检查有 6 道示例题。无待执行的入库请求。

## 两级分类更新

迁移 interviews:7 新增 subcategories 表，并在 membership 中记录每道题在各大类下的小类。题库和随机练习支持多选路径。管理页可创建小类，题目详情可调整小类。两个 Skill 支持 list:java/collections、subcategorySlugs 和 UPDATE 的 patch.subcategory。最新状态以 git status 和运行中的服务为准。
