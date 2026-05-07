# LuLuMarket - 完整 Web3 NFT 市场项目

一个真实的 Web3 NFT 市场全栈项目，覆盖：智能合约 + Java 后端 + Next.js 前端，**全部使用 2026 年的现代技术栈**。

## 技术栈

### 智能合约
- **Solidity** 0.8.20
- **Foundry**（forge / anvil / cast）
- **OpenZeppelin Contracts** 5.x（EIP-712 / ReentrancyGuard）

### 后端
- **Java 21**（最新 LTS）
- **Spring Boot 3.4**
- **Spring Security 6** + JWT
- **web3j 4.12**（链交互）
- **PostgreSQL 15** + **Redis 7**
- **Flyway** 数据库迁移
- **Resilience4j** 限流熔断
- **Testcontainers** 集成测试
- **SpringDoc OpenAPI**
- **Micrometer + Prometheus** 监控

### 前端
- **Next.js 15**（App Router）
- **React 19**
- **TypeScript 5.7**
- **wagmi v2 + viem v2**（替代过时的 ethers.js）
- **RainbowKit v2**（钱包连接 UI）
- **TanStack Query v5**
- **Tailwind CSS 3.4**
- **react-hot-toast** + **lucide-react**

## 项目结构

```
lulumarket/
├── contracts/                # Foundry 智能合约
│   ├── src/                  # LuLuCoin / LuLuNFT / LuLuMarketplace
│   ├── test/                 # 完整测试
│   └── script/Deploy.s.sol
│
├── backend/                  # Spring Boot 后端
│   └── src/main/java/com/lulu/market/
│       ├── auth/             # SIWE 钱包登录
│       ├── listing/          # EIP-712 链下挂单
│       ├── indexer/          # 扫块器（核心）
│       ├── blockchain/       # web3j 封装 + Nonce 管理
│       ├── nft/ user/ order/
│       ├── config/           # Web3Config + CorsConfig + SecurityConfig
│       └── common/
│
├── frontend/                 # Next.js 15 前端
│   └── src/
│       ├── app/              # App Router 页面
│       │   ├── page.tsx      # 浏览挂单
│       │   ├── mint/         # 铸造 NFT
│       │   ├── list/         # 创建挂单（EIP-712）
│       │   └── profile/      # 我的资产
│       ├── components/       # 组件
│       └── lib/              # wagmi/api/auth/eip712
│
├── docker-compose.yml        # PG + Redis
├── README.md (本文件)
├── STARTUP.md                # 详细启动手册
├── PROJECT_SUMMARY.md        # 项目交付清单
└── GETTING_STARTED.md
```

## 完整启动（4 个终端）

### 1. 启动依赖
```bash
docker-compose up -d
```

### 2. 启动本地链 + 部署合约
```bash
# Terminal A
anvil

# Terminal B
cd contracts
forge install OpenZeppelin/openzeppelin-contracts foundry-rs/forge-std --no-commit
forge test
export PRIVATE_KEY=0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80
forge script script/Deploy.s.sol --rpc-url http://127.0.0.1:8545 --broadcast
```

记下输出的 3 个合约地址。

### 3. 启动后端
```bash
# 把合约地址填到 backend/src/main/resources/application-dev.yml 的 web3.contracts
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
# http://localhost:8080/swagger-ui.html
```

### 4. 启动前端
```bash
cd frontend
cp .env.local.example .env.local
# 填好合约地址（与后端一致）

pnpm install   # 或 npm install
pnpm dev       # 或 npm run dev
# http://localhost:3000
```

## 完整流程演示

1. 浏览器打开 http://localhost:3000
2. **Connect Wallet**（RainbowKit 弹窗，选 MetaMask）→ 切到 Anvil 31337
3. 点 **Sign In**（钱包弹出签名 message → 后端验证 → 拿 JWT）
4. 进入 **Mint NFT** 页 → 输入 IPFS URI → **Mint NFT**（钱包弹链上交易）
5. 几秒后 backend indexer 扫到 Transfer 事件 → DB 入库
6. 进入 **My Profile** 看到刚铸造的 NFT
7. 点 NFT 卡上的 **List for Sale** → 跳到 `/list`
8. 设置价格 → **Sign & List**（钱包弹 EIP-712 typed data 签名，**0 gas**）
9. 后端验证签名 → 入库
10. 切换到另一个钱包账户（同样登录）
11. 在首页看到挂单 → 点 **Buy**
12. 钱包弹两次：approve LuLuCoin + fillListing
13. 几秒后 indexer 扫到 ListingFilled 事件 → 更新 NFT owner、订单入库
14. 在 My Profile 看到购买记录 + 新拥有的 NFT

**整个过程涉及 Web3 后端的所有核心能力**：钱包登录、EIP-712 签名验证、链上 indexer、reorg 处理、nonce 管理、事件解析、状态同步。

## 文档导航

| 文档 | 用途 |
| --- | --- |
| `STARTUP.md` | 详细的启动步骤与排错 |
| `PROJECT_SUMMARY.md` | 完整交付清单 + Web3 要点 checklist |
| `GETTING_STARTED.md` | API 测试 + cast 命令演示 |
| `frontend/README.md` | 前端单独说明 |
| `backend/.../*.java` | 关键代码都有详细注释 |

## 重点学习路径

按这个顺序读代码理解最快：

1. **`contracts/src/LuLuMarketplace.sol`** — 看链下挂单 + 链上结算
2. **`backend/.../listing/service/Eip712Verifier.java`** — 后端如何验证 EIP-712 签名
3. **`backend/.../indexer/service/BlockScannerService.java`** — Web3 后端的核心：扫块 + 游标
4. **`backend/.../indexer/service/ReorgHandler.java`** — 链重组处理（很多教程跳过）
5. **`backend/.../auth/service/SiweAuthService.java`** — SIWE 登录全流程
6. **`backend/.../blockchain/service/NonceManager.java`** — 高并发交易的 nonce 管理
7. **`frontend/src/app/list/page.tsx`** — 前端如何用 wagmi 做 EIP-712 签名
8. **`frontend/src/components/listing-card.tsx`** — 前端如何调合约（approve + fillListing）
9. **`frontend/src/lib/auth.ts`** — 前端 SIWE 登录实现

## 简历项目描述模板

> **LuLuMarket** | 全栈 Web3 NFT 市场 | Solidity + Java 21 + Next.js 15
>
> 自主设计与实现端到端 NFT 交易市场
> - **合约**：基于 EIP-712 typed data 的链下挂单 + 链上结算（Marketplace Seaport 简化版），含 ReentrancyGuard、防重复成交、平台手续费机制
> - **后端**：Spring Boot 3.4 + web3j；实现 SIWE 钱包登录、EIP-712 签名手动验证、生产级 Indexer（扫块+游标+12 区块确认+reorg 自动恢复）、Redis 原子 Nonce 管理
> - **前端**：Next.js 15 + React 19 + wagmi v2 + RainbowKit v2，TypeScript 全类型安全，TanStack Query 自动缓存
> - **工程化**：Foundry 合约测试 + Testcontainers 后端集成测试 + Docker 一键起依赖 + Swagger / Prometheus 全套
