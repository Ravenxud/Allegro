# Allegro 配套后端（P1）

给 Allegro 浏览器提供**托管同步**的最小后端：一个 **WebDAV 门面 + 同步密钥**。

- **零依赖**：只用 Node 标准库（`node:http` / `node:sqlite` / `node:crypto`），
  不需要 `npm install`，没有原生编译
- **零客户端改动**：Allegro 现有的 WebDAV 同步填上本服务地址 + 密钥就能用
- **不需要账号系统**：没有邮箱、密码、注册，只有一把同步密钥

设计文档见 [`../docs/backend/NODE_BACKEND_DESIGN.md`](../docs/backend/NODE_BACKEND_DESIGN.md)。

---

## 为什么是 WebDAV 门面

客户端 `sync/WebDavClient.kt` 只用到 4 个动词，且响应语义是固定的：

| 动词 | 客户端期望 |
|---|---|
| `PROPFIND` | 2xx 存在 / 401 认证失败 |
| `MKCOL` | 2xx 或 405（已存在都算成功）|
| `PUT` | 2xx 成功 |
| `GET` | 2xx 返回字节；**404 = 首次同步（正常）** |

我们把这 4 个动词实现出来，客户端就把它当普通 WebDAV 用——
用户只要把「服务器地址」填成 `https://你的域名/dav/`，「密码」填同步密钥即可。

---

## 快速开始

### 1. 本机跑起来（不需要 Docker）

```bash
cd backend

# Windows / macOS / Linux 任意
ADMIN_TOKEN=dev-token-123 node src/server.mjs
```

看到这两行就说明起来了：

```json
{"level":"info","msg":"database ready","path":".../data/allegro.db"}
{"level":"info","msg":"listening","port":3000,"bodyLimit":8388608,"admin":true}
```

### 2. 创建一个同步组，拿到密钥

```bash
curl -s -X POST http://127.0.0.1:3000/admin/groups \
  -H "X-Admin-Token: dev-token-123"
```

```json
{"id":"4ef5a226-...","key":"k7Qm2xR9fLp4vN8sT1wY6zB3cD5eH0jA2nM4oP7rS9u"}
```

`key` **只在这里返回一次**，请立刻保存。

### 3. 在 Allegro 里配置

| 字段 | 填什么 |
|---|---|
| 服务器地址 | `https://你的域名/dav/`（本机测试：`http://192.168.x.x:3000/dav/`）|
| 用户名 | `allegro`（随便填，服务端不校验）|
| 密码 | **上一步拿到的 key** |
| 目录 | `Allegro`（默认即可）|

点「测试连接」→ PROPFIND 返回 207 → 通过。

### 4. 另一台设备

填**同一把 key**，同步后两台设备书签互见。

---

## 同步合并语义

服务端在 `PUT` 时会把上传的完整状态与已存内容合并：

| 数据 | 合并方式 |
|---|---|
| 文件夹 | 按 `id` 取并集；同 id 以本次上传为准 |
| 书签 | 按 `url` 取并集；同 url 以 `exportedAt` 较新的一方为准 |
| 站点设置 | 按 `host` 覆盖，双方独有的都保留 |
| 广告白名单 | 并集去重 |
| 偏好 | 以 `exportedAt` 较新的一方为准，对方独有的 key 补进来 |

**已知局限（如实说明）**：payload 里没有"删除"这个事实，所以**删除不会跨设备传播**——
设备 A 删了书签，设备 B 同步后它还会回来。这与直接使用 WebDAV 的行为一致（不会更差）。
真正的删除传播需要客户端在 payload 里加墓碑（`deletedAt`），属于 P4。

**并发安全**：`读 → 合并 → 写` 在同一个 SQLite 事务里完成，两台设备同时同步不会丢更新
（有回归测试 `并发 PUT 不丢更新` 守着）。

**数据安全**：载荷无法解析时（未来客户端 schema 升级、或上传的不是 JSON）
服务端**原样透传**，不合并、不丢弃——宁可这次不同步，也不毁用户数据。

---

## 管理接口

都需要 `X-Admin-Token` 头，值等于环境变量 `ADMIN_TOKEN`。

| 方法 | 路径 | 说明 |
|---|---|---|
| `POST` | `/admin/groups` | 新建同步组，返回 `{id, key}`（key 只返回一次）|
| `GET` | `/admin/groups` | 列出所有组（**不含密钥**，只有 id/时间/文件数）|
| `DELETE` | `/admin/groups/:id` | 吊销并**物理删除**该组全部数据 |
| `GET` | `/admin/stats` | `{groups, files, bytes}` |
| `GET` | `/healthz` | 健康检查（无需认证）|

```bash
# 列表
curl -s http://127.0.0.1:3000/admin/groups -H "X-Admin-Token: dev-token-123"

# 吊销（用户要求删除数据时用）
curl -s -X DELETE http://127.0.0.1:3000/admin/groups/<id> \
  -H "X-Admin-Token: dev-token-123"
```

---

## 部署（Docker + 自动 HTTPS）

```bash
cd backend

# 1) 配置
cp .env.example .env
#    编辑 .env，把 ADMIN_TOKEN 改成随机串：openssl rand -base64 32
#    编辑 Caddyfile，把 sync.example.com 换成你的域名

# 2) 起服务
docker compose up -d

# 3) 验证
curl -s https://你的域名/healthz     # {"ok":true}
```

Caddy 会自动申请并续期 Let's Encrypt 证书，不需要手动配 nginx/证书。
数据存在 `backend/data/`（挂载卷），备份这个目录即可。

单机 1 核 1G 足够几百用户（同步是低频小文件）。

---

## 环境变量

| 变量 | 默认 | 说明 |
|---|---|---|
| `PORT` | `3000` | 监听端口 |
| `DATABASE_PATH` | `./data/allegro.db` | SQLite 路径 |
| `ADMIN_TOKEN` | 空 | 管理口令；**不设则管理接口整体关闭**（返回 404）|
| `MAX_BODY_BYTES` | `8388608`（8 MiB）| 请求体上限；正常同步文件只有几十 KB |
| `LOG_LEVEL` | `info` | `debug` / `info` / `warn` / `error` |

---

## 安全说明

| 项 | 做法 |
|---|---|
| 传输 | 生产**必须 HTTPS**（Caddy 自动证书）+ HSTS |
| 密钥存储 | 库里只存 `sha256(key)`，明文只在创建时返回一次 |
| 密钥比较 | 定长比较（`timingSafeEqual`），避免计时侧信道 |
| 限流 | 同步 120 次/分/组；管理 30 次/分/IP |
| 路径穿越 | 拒绝 `..`、`/`、`\`、NUL、控制字符；段长 ≤ 255 |
| 请求体 | 超限立即断连，不读进内存 |
| 日志 | **不记录密钥、不记录 payload 内容** |
| 数据删除 | `DELETE /admin/groups/:id` 物理删除，不留备份 |

**密钥就是凭证**：拿到 key 就能读写该组数据。没有邮箱可找回，
泄露了只能「新建组 + 所有设备重新配置」。

---

## 测试

```bash
npm test          # 或 node --test test/*.test.mjs
```

35 个测试，覆盖：

- **合并逻辑**（17 个）：并集、冲突取舍、缺字段兜底、往返序列化一致性
- **端到端**（18 个）：按客户端真实调用顺序打一遍、两台设备交替同步、
  同 URL 冲突、并发不丢更新、中文目录名、认证失败、路径穿越、超大请求体、
  非 JSON 透传、管理接口、吊销后立即失效

---

## 代码结构

```
backend/
├── src/
│   ├── server.mjs    HTTP 服务、路由、限流、日志、优雅退出
│   ├── webdav.mjs    PROPFIND / MKCOL / PUT / GET 实现
│   ├── db.mjs        node:sqlite 存储（同步组 / 目录 / 文件）
│   ├── payload.mjs   载荷解析、校验、序列化（对齐 SyncPayload.kt）
│   ├── merge.mjs     保守合并算法
│   └── auth.mjs      同步密钥生成 / 哈希 / Basic 解析
├── test/
│   ├── merge.test.mjs   合并与解析单测
│   └── e2e.test.mjs     真实 HTTP 端到端
├── Dockerfile           node:24-alpine，非 root 运行，健康检查
├── docker-compose.yml   api + caddy
├── Caddyfile            自动 HTTPS
└── .env.example
```

---

## 后续阶段（未实现）

| 阶段 | 内容 | 客户端改动 |
|---|---|---|
| P2 | 更新分发：镜像 GitHub Releases 为同构 JSON + APK 下载 | `update/UpdateRepository.kt` host 可配 |
| P3 | 规则聚合：4 组广告规则缓存 + ETag | `adblock/AdBlockRepository.kt` 规则源可配 |
| P4 | schema v2 墓碑，删除能跨设备传播 | `sync/SyncPayload.kt` 增 `deletedAt` |

这三项的设计都在 `docs/backend/NODE_BACKEND_DESIGN.md` 里，P1 先跑通同步验证价值。
