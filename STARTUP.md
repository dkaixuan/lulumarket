# LuLu Demo Hub 启动指南（本地无 Docker 版）

仓库已演化为 **多项目 monorepo**：单 Spring Boot 后端 + 单 Next.js 前端 + 多个独立 Foundry 合约项目。

## 目录结构

```
lulumarket/
├── contracts/
│   ├── lulumarket/                  # NFT 市场合约
│   │   ├── foundry.toml  src/  test/  script/  lib/  .env
│   └── erc20/                       # ERC20 教学合约（LuLuCoin mint/burn）
│       ├── foundry.toml  src/LuLuCoin.sol  test/  script/  lib/  .env
│
├── backend/                         # 单 Spring Boot 应用
│   └── src/main/java/com/lulu/market/
│       ├── shared/                  # auth / blockchain / common / config / user / indexer
│       └── projects/
│           ├── lulumarket/          # listing / nft / order / indexer
│           └── erc20/               # 余额查询 + Mint/Burn 历史 indexer
│
├── frontend/                        # 单 Next.js 应用，左侧 Sidebar 切项目
│   └── src/app/
│       ├── page.tsx                 # 项目卡片首页
│       └── projects/
│           ├── lulumarket/          # browse / mint / list / profile
│           └── erc20/               # ERC20 demo
│
└── STARTUP.md
```

## 前置依赖

| 工具         | 版本   | 安装                                                      |
| ------------ | ------ | --------------------------------------------------------- |
| JDK          | 21     | `sudo apt install -y openjdk-21-jdk`                      |
| Maven        | 3.8+   |                                                           |
| Node.js      | 20+    |                                                           |
| Foundry      | 最新   | `curl -L https://foundry.paradigm.xyz \| bash && foundryup` |
| psql 客户端  | 任意   | `sudo apt install -y postgresql-client`                   |
| PostgreSQL 15+ / Redis 7+ | 装在 Windows 宿主                              |

WSL 默认通过 `172.30.32.1` 访问 Windows 宿主的 PG/Redis。重启 WSL 网关 IP 可能变，跑 `ip route show | grep default` 确认。

## 一次性准备

```bash
# 1. 探测宿主连通性
HOST=$(ip route show | awk '/default/ {print $3}')
(echo > /dev/tcp/$HOST/5432) 2>&1 && echo "PG OK"   || echo "PG FAIL"
(echo > /dev/tcp/$HOST/6379) 2>&1 && echo "Redis OK" || echo "Redis FAIL"

# 2. 创建数据库
PGPASSWORD=a666888 psql -h $HOST -U postgres -lqt | grep lulumarket || \
  PGPASSWORD=a666888 psql -h $HOST -U postgres -c "CREATE DATABASE lulumarket;"

# 3. 装合约依赖（每个项目各一次）
( cd contracts/lulumarket && forge install OpenZeppelin/openzeppelin-contracts foundry-rs/forge-std )
( cd contracts/erc20      && forge install OpenZeppelin/openzeppelin-contracts foundry-rs/forge-std )

# 4. 装前端依赖
( cd frontend && npm install )
```

环境变量文件已经配好：
- `contracts/lulumarket/.env`：`PRIVATE_KEY` + `RPC_URL`
- `contracts/erc20/.env`：`OWNER_PRIVATE_KEY` + `OWNER_ADDRESS` + `RPC_URL`
- `frontend/.env.local`：合约地址、后端 URL、链 ID

> 这里用的私钥是 anvil 默认账户 #0，公开私钥，仅本地测试。

## 日常启动（4 个终端）

### Terminal 1 — 本地链
```bash
anvil
```

### Terminal 2 — 部署各项目的合约
> anvil 重启后链状态会清空，需要重新部署。
> 同一个 anvil 账户连续部署会按 nonce 递增分配确定性地址。
```bash
# 1) 部署 lulumarket 三件套
cd ~/projects/lulumarket/contracts/lulumarket
source .env
forge script script/Deploy.s.sol --rpc-url $RPC_URL --broadcast

# 2) 部署 erc20 项目的 LuLuCoin（独立的一份）
cd ~/projects/lulumarket/contracts/erc20
source .env
forge script script/DeployLuLuCoin.s.sol --rpc-url $RPC_URL --broadcast

# 3) 部署 merkle-airdrop（需要先启后端拿 root，见下方）
```

#### merkle-airdrop 部署需要"两步走"

合约构造器需要 `MERKLE_ROOT`，它由后端基于 `application.yml` 的 allowlist 计算。流程：

```bash
# Step 3.1: 先启后端（哪怕 erc20/lulumarket 还没部署也行）
cd ~/projects/lulumarket/backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev

# 启动日志里会看到一行（在大量 SQL 日志里找）：
#   [merkle-airdrop] Merkle root for airdrop: 0xabcd...

# Step 3.2: 拷贝那个 root 到 contracts/merkle-airdrop/.env 的 MERKLE_ROOT
# 然后部署合约
cd ~/projects/lulumarket/contracts/merkle-airdrop
source .env
forge script script/DeployMerkleAirDrop.s.sol --rpc-url $RPC_URL --broadcast

# Step 3.3: 部署后看输出里的 contractAddress（两个，先 LuLuCoin 后 LLCAirDrop）
cat broadcast/DeployMerkleAirDrop.s.sol/31337/run-latest.json | grep -E '"contractAddress"|"contractName"'

# Step 3.4: 把 LuLuCoin 和 LLCAirDrop 的两个地址回填到：
#   - backend/.../application-dev.yml 的 web3.projects.merkle-airdrop.contracts.{lulu-coin,airdrop}
#   - frontend/.env.local 的 NEXT_PUBLIC_AIRDROP_TOKEN_ADDRESS / NEXT_PUBLIC_AIRDROP_ADDRESS

# Step 3.5: 重启后端 + 重启前端 npm run dev
```

> ⚠️ 改 allowlist 后 root 会变，必须重新走一遍 Step 3.1 → 3.5（重新部署）。

部署地址速查表（**清空 anvil 后顺序部署 lulumarket → erc20 → merkle-airdrop** 时）：
| 项目              | 合约                | nonce | 地址（默认） |
| ----------------- | ------------------- | ----- | ------------ |
| lulumarket        | LuLuCoin            | 0     | 0x5FbDB2315678afecb367f032d93F642f64180aa3 |
| lulumarket        | LuLuNFT             | 1     | 0xe7f1725E7734CE288F8367e1Bb143E90bb3F0512 |
| lulumarket        | LuLuMarketplace     | 2     | 0x9fE46736679d2D9a65F0992F2272dE9f3c7fa6e0 |
| erc20             | LuLuCoin            | 3     | 0xCf7Ed3AccA5a467e9e704C703E8D87F634fB0Fc9 |
| merkle-airdrop    | LuLuCoin            | 4     | 0xDc64a140Aa3E981100a9becA4E685f962f0cF6C9 |
| merkle-airdrop    | LLCAirDrop          | 5     | 0x5FC8d32690cc91D4c39d9d3abcBD16989F875707 |

> 实际部署完一定要看 `broadcast/.../run-latest.json` 里的真实地址回填。如果不是按上面顺序部署，nonce 会不同。

### Terminal 3 — 后端
```bash
cd ~/projects/lulumarket/backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
- API:     http://localhost:8080
- Swagger: http://localhost:8080/swagger-ui.html
- Health:  http://localhost:8080/actuator/health

新增的接口：
- erc20:
  - `GET /api/erc20/info`              （公开）
  - `GET /api/erc20/balance/{address}` （公开）
  - `GET /api/erc20/events`            （需 JWT）
  - `GET /api/erc20/events/me`         （需 JWT）
- merkle-airdrop:
  - `GET /api/merkle-airdrop/info`                 （公开，含 Merkle root）
  - `GET /api/merkle-airdrop/allocation/{address}` （公开，返回 amount + proof）
  - `GET /api/merkle-airdrop/claims`               （公开，历史领取列表）

### Terminal 4 — 前端
```bash
cd ~/projects/lulumarket/frontend
npm run dev   # http://localhost:3000
```
左侧 Sidebar 切换项目：**LuLuMarket** / **ERC20 Mint** / **Merkle Airdrop**。

## 验证流程

### lulumarket 流程
```bash
# 拿 nonce → 用 cast 签名 → 提交 verify 拿 JWT
curl "http://localhost:8080/api/auth/nonce?address=0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266"
# (略，参考之前版本)

# 铸 NFT
cast send 0xe7f1725E7734CE288F8367e1Bb143E90bb3F0512 \
  "mint(string)" "ipfs://demo-uri" --value 0.001ether \
  --private-key 0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80 \
  --rpc-url http://127.0.0.1:8545

cast rpc anvil_mine 5 --rpc-url http://127.0.0.1:8545   # 触发 indexer
```

### erc20 流程
```bash
# 链上 mint（owner 调）
cast send 0x5FbDB2315678afecb367f032d93F642f64180aa3 \
  "mint(uint256)" 100000000000000000000 \
  --private-key 0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80 \
  --rpc-url http://127.0.0.1:8545

cast rpc anvil_mine 5 --rpc-url http://127.0.0.1:8545

# 后端读
curl http://localhost:8080/api/erc20/info
curl http://localhost:8080/api/erc20/balance/0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266
```

也可以直接打开 http://localhost:3000/projects/erc20 在 UI 上点 Mint / Burn。

### merkle-airdrop 流程
```bash
# 1. 后端日志里拿 Merkle root，部署合约后回填地址（见上文 Step 3）

# 2. 用 anvil 账户 #1（白名单成员）的私钥连接钱包，访问：
#    http://localhost:3000/projects/merkle-airdrop
#    页面会显示分配额度 (5 LLC) + Claim 按钮

# 3. 点 Claim → 钱包签名 → 上链 → 几秒后历史表会出现该笔 claim

# 命令行验证：
curl http://localhost:8080/api/merkle-airdrop/info
curl http://localhost:8080/api/merkle-airdrop/allocation/0x70997970C51812dc3A010C7d01b50e0d17dc79C8
curl http://localhost:8080/api/merkle-airdrop/claims
```

#### Anvil 账户速查（whitelist 成员）
- 账户 #1：`0x70997970C51812dc3A010C7d01b50e0d17dc79C8`，pk `0x59c6995e998f97a5a0044966f0945389dc9e86dae88c7a8412f4603b6b78690d`，分配 5 LLC
- 账户 #2：`0x3C44CdDdB6a900fa2b585dd299e03d12FA4293BC`，pk `0x5de4111afa1a4b94908f83103eb1f1706367c2e68ca870fc3fb9a804cdab365a`，分配 100 LLC
- 账户 #3：`0x90F79bf6EB2c4f870365E785982E1f101E93b906`，pk `0x7c852118294e51e653712a81e05800f419141751be58f605c371e15141b007a6`，分配 5 LLC

### 看数据
```bash
PGPASSWORD=a666888 psql -h $HOST -U postgres -d lulumarket
\dt
SELECT * FROM erc20_events;
SELECT * FROM airdrop_claims;
SELECT * FROM index_cursors;          -- 各 indexer 各一条游标
SELECT * FROM nfts;
```

## 常见问题

**Q: erc20 indexer 不动 / 没数据**
A:
1. `application-dev.yml` 里 `web3.projects.erc20.contracts.lulu-coin` 是不是占位 `0x000...`？默认值是 lulumarket 的 LuLuCoin 地址，仅当先部署 lulumarket 时正确。
2. `safe-depth=2`，需要 `cast rpc anvil_mine 5` 多挖几个块触发。

**Q: 前端 erc20 页 "需要登录" 不消失**
A: 先去 lulumarket 那边连钱包做一次 SIWE 登录，JWT 是全站共享的。

**Q: 后端启动报 "Web3Config 找不到合约地址"**
A: 检查 `application-dev.yml` 的 `web3.projects.<project>.contracts.*` 三块都填了。

**Q: 端口占用**
A:
- 5432 / 6379：用 `DB_PORT` / `REDIS_PORT` 覆盖
- 8080：改 `application.yml` 的 `server.port`
- 3000：`PORT=3001 npm run dev`

## 添加新项目（未来）

1. `contracts/<新项目名>/`：新建 Foundry 项目（`forge init`）
2. `backend/src/main/java/com/lulu/market/projects/<新项目名>/`：复制 erc20 模块结构（config / entity / repository / service / controller / indexer）
3. `application.yml`：加 `web3.projects.<新项目名>.contracts.*` 一段
4. `backend/src/main/resources/db/migration/V<N>__<新项目名>.sql`：建表
5. `frontend/src/lib/projects.ts`：在 `PROJECTS` 数组加一项
6. `frontend/src/app/projects/<新项目名>/`：写页面
7. 如有需要的合约地址 → `frontend/.env.local`
