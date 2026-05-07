# 添加新项目规范

本文档定义在本 monorepo 中**新增一个 demo 项目**的目录约定、命名规则与必做步骤，确保多项目之间彼此隔离、共享基础设施可复用。

> 现有项目作为模板：`lulumarket`（NFT 市场，复杂版） / `erc20`（最小 ERC20，简单版）。新增项目优先**抄 erc20**，因为它依赖最少。

## 命名规范

- 项目 slug：**全小写、kebab-case**、英文。例：`erc20`、`erc721-staking`、`vault-v1`。
- slug 一旦定下，会同时出现在：合约目录名、Java 包名（`projects.<slug>`）、前端路由（`/projects/<slug>`）、配置前缀（`web3.projects.<slug>`）、Flyway 表前缀。**保持一致，不要起别名**。

## 目录约定

每个新项目都要在三个层各加一个同名目录：

```
contracts/<slug>/                       # 独立的 Foundry 子项目
backend/src/main/java/com/lulu/market/projects/<slug>/
frontend/src/app/projects/<slug>/
```

**禁止**：
- 跨项目互相 import（`projects.foo` 不允许 `import projects.bar.*`）。共享逻辑必须放 `shared/`。
- 把项目专属合约地址、indexer 配置放在 `shared/config/Web3Config` 里。
- 在 `shared/` 下出现任何 `lulumarket` / `erc20` 的字眼。

## 必做步骤（清单）

### 1. 合约层 `contracts/<slug>/`

```bash
mkdir -p contracts/<slug>
cd contracts/<slug>
forge init --no-git --no-commit .            # 或手写 foundry.toml
forge install OpenZeppelin/openzeppelin-contracts foundry-rs/forge-std
```

创建：
- `foundry.toml`（remappings 指向 `lib/`）
- `src/<合约>.sol`
- `test/<合约>Test.t.sol`
- `script/Deploy.s.sol`：从 env 读私钥（如 `vm.envUint("PRIVATE_KEY")`）+ `vm.startBroadcast`
- `.env`（私钥、RPC_URL）+ `.env.example` + `.gitignore`（屏蔽 `cache/ out/ broadcast/ .env`）

部署后会得到合约地址，回填到下面 (3) (5) 两个文件。

### 2. 后端：复制 erc20 模块为模板

完整结构（按需裁剪）：

```
backend/src/main/java/com/lulu/market/projects/<slug>/
├── config/<Slug>Properties.java          # @ConfigurationProperties("web3.projects.<slug>")
├── entity/<X>.java                        # JPA 实体
├── repository/<X>Repository.java          # JpaRepository
├── service/<Slug>ReadService.java         # 链上 view 调用（web3j）
├── indexer/
│   ├── <Slug>EventParser.java             # 单个 log → 实体
│   └── <Slug>IndexerService.java          # @Scheduled 扫块循环
├── dto/<Slug>Dtos.java
└── <Slug>Controller.java                  # @RestController("/api/<slug>")
```

要点：
- `<Slug>Properties` 必须用前缀 `web3.projects.<slug>`，不要复用 `web3.contracts`。
- indexer 复用 `shared.indexer.service.CursorService` + `IndexedBlockRepository` + `Web3Service`；游标 `name` 用 `<slug>-events`，与 lulumarket 区分开。
- Controller 路径前缀 `/api/<slug>/`，公开接口（read-only）写进 `shared/config/SecurityConfig` 的 `permitAll` 白名单。
- 凡需登录的接口直接用 `@AuthenticationPrincipal String currentAddress` 拿当前钱包地址（SIWE/JWT 已在 `shared` 提供，无需重复造）。

### 3. 数据库迁移

新增 Flyway 文件 `backend/src/main/resources/db/migration/V<N>__<slug>.sql`：

```sql
-- N 取下一个未用编号（当前最大是 V4）
CREATE TABLE <slug>_<topic> (
    id BIGSERIAL PRIMARY KEY,
    ...
    UNIQUE(tx_hash, log_index)        -- indexer 幂等所必需
);
CREATE INDEX idx_<slug>_<topic>_<col> ON <slug>_<topic>(<col>);
```

- **表名加项目前缀**：`erc20_events`、`vault_deposits` 等，避免不同项目撞表。
- 索引名同样加前缀。

### 4. 后端配置 `application.yml` + `application-dev.yml`

```yaml
web3:
  projects:
    <slug>:
      contracts:
        <name>: "0x0000000000000000000000000000000000000000"   # application.yml 里写占位
        # application-dev.yml 里写真实部署地址
      indexer:
        enabled: true
        safe-depth: 2
        batch-size: 200
        scan-interval-ms: 3000
```

### 5. 前端：注册进 sidebar

打开 `frontend/src/lib/projects.ts`，在 `PROJECTS` 数组追加一项：

```ts
{
  slug: "<slug>",
  name: "显示名",
  description: "一行说明",
  href: "/projects/<slug>"
}
```

### 6. 前端页面 `frontend/src/app/projects/<slug>/`

- 至少有 `page.tsx`。多 tab 时再加 `layout.tsx`（参考 `projects/lulumarket/layout.tsx` 的实现）。
- 链上读写一律用 **wagmi/viem**，不要引入 ethers。
  - 读：`useReadContract`
  - 写：`useWriteContract` + `useWaitForTransactionReceipt`
- 请求后端用 `@/lib/api` 里的 `api`（已自动带 JWT、自动刷新 token）。
- 合约地址放 `frontend/src/lib/contracts.ts` 的 `CONTRACTS` 对象里，从 `process.env.NEXT_PUBLIC_<SLUG>_<NAME>_ADDRESS` 读。

### 7. 前端环境变量 `frontend/.env.local`

```env
NEXT_PUBLIC_<SLUG>_<NAME>_ADDRESS=0x...
```

### 8. 启动文档

更新 `STARTUP.md` 的合约部署步骤表，把新项目部署命令加进去。

## 验收清单

提交前自检：

- [ ] `cd contracts/<slug> && forge build` 通过
- [ ] `cd backend && mvn compile` 通过
- [ ] `cd frontend && npx tsc --noEmit` 通过
- [ ] Flyway migration 编号无冲突，能从空库一路 migrate 上来
- [ ] 后端启动后 `/swagger-ui.html` 能看到新接口
- [ ] 前端 Sidebar 看到新项目卡片，点击能进入
- [ ] 新项目代码里**没有** `import com.lulu.market.projects.<其他slug>.*`
- [ ] 新项目代码里**没有**直接读 `web3.contracts.*`（应读 `web3.projects.<slug>.contracts.*`）

## 反例 / 不要这样做

- ❌ 把新项目的合约塞进 `contracts/lulumarket/src/`
- ❌ 后端 controller 路径用 `/api/<旧路径>`，靠路径区分项目
- ❌ 共用同一张表，靠多加一列 `project_name` 区分
- ❌ 在 `Web3Config` 里加 `getMyNewProjectContract()` 方法
- ❌ 前端把新项目页面塞进 `app/<slug>/`（应该在 `app/projects/<slug>/`）
- ❌ 用 ethers 而不是 wagmi
- ❌ 把私钥写进代码或非 `.env` 文件
