# LuLuMarket Frontend

基于 Next.js 15 + React 19 + wagmi v2 + RainbowKit v2 的现代 Web3 前端。

## 技术栈

| 类别 | 技术 | 版本 |
| --- | --- | --- |
| 框架 | Next.js（App Router） | 15.x |
| UI 库 | React | 19.x |
| 类型 | TypeScript | 5.7 |
| 链交互 | wagmi + viem | v2 |
| 钱包 UI | RainbowKit | v2 |
| 数据 | TanStack Query | v5 |
| 样式 | Tailwind CSS | 3.4 |
| HTTP | Axios | — |
| 通知 | react-hot-toast | — |
| 图标 | lucide-react | — |

## 启动

```bash
cd frontend
cp .env.local.example .env.local
# 编辑 .env.local，填好合约地址（与后端一致）

# 推荐 pnpm
npm install -g pnpm
pnpm install
pnpm dev

# 或者 npm
npm install
npm run dev
```

打开 http://localhost:3000

## 主要页面

| 路径 | 功能 |
| --- | --- |
| `/` | 浏览所有挂单 |
| `/mint` | 铸造新 NFT |
| `/list` | 创建挂单（链下 EIP-712 签名） |
| `/profile` | 我的 NFT + 购买历史 |

## 核心 Web3 流程实现

### 1. 钱包连接（RainbowKit）
- 自动支持 MetaMask、WalletConnect、Coinbase Wallet 等
- 见 `src/lib/wagmi.ts` + `src/components/connect-wallet.tsx`

### 2. SIWE 钱包登录
- 流程：拿 nonce → personal_sign → 后端验证 → 拿 JWT
- 见 `src/lib/auth.ts`

### 3. EIP-712 链下挂单
- 用 `useSignTypedData` 让钱包对结构化数据签名
- 签名是 0 gas 的（不上链）
- 见 `src/app/list/page.tsx` + `src/lib/eip712.ts`

### 4. 链上交易（fillListing / approve / mint）
- 用 `useWriteContract` 发起交易
- `useWaitForTransactionReceipt` 等待确认
- 见 `src/components/listing-card.tsx` + `src/app/mint/page.tsx`

### 5. 后端 API 调用
- Axios 实例自动附带 JWT
- React Query 做缓存/自动重试
- 见 `src/lib/api.ts`

## 与后端的接口对接

| 前端调用 | 后端接口 |
| --- | --- |
| 登录 | `GET /api/auth/nonce` + `POST /api/auth/verify` |
| 浏览挂单 | `GET /api/listings` |
| 创建挂单 | `POST /api/listings`（带 JWT） |
| 我的 NFT | `GET /api/nfts/owner/{address}` |
| 购买历史 | `GET /api/orders/buyer/{address}` |

## 与合约的直接交互

部分操作前端直接调合约（不走后端）：
- `mint`：铸造 NFT（调 LuLuNFT.mint）
- `approve` / `setApprovalForAll`：授权合约转移代币 / NFT
- `fillListing`：买家成交（调 LuLuMarketplace.fillListing）

成交后**后端 indexer 会扫到事件并自动同步状态**，前端通过 React Query 的 `refetchInterval` 自动看到更新。

## 配置说明

`.env.local` 必填：
```
NEXT_PUBLIC_BACKEND_URL=http://localhost:8080
NEXT_PUBLIC_CHAIN_ID=31337
NEXT_PUBLIC_LULU_COIN_ADDRESS=0x...
NEXT_PUBLIC_LULU_NFT_ADDRESS=0x...
NEXT_PUBLIC_MARKETPLACE_ADDRESS=0x...
NEXT_PUBLIC_WALLETCONNECT_PROJECT_ID=  # 去 cloud.walletconnect.com 申请
```

`WALLETCONNECT_PROJECT_ID` 不填也能用（仅 MetaMask 等浏览器钱包），但用手机扫码连接需要它。
