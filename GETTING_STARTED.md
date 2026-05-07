# LuLuMarket 启动手册

完整的本地端到端跑通指南（WSL Ubuntu 环境）。

## 0. 前置条件

- WSL Ubuntu 已安装 Foundry / Node / Docker
- Java 17 + Maven
- 一个 EVM 钱包浏览器扩展（MetaMask）

## 1. 复制项目到 WSL

```bash
mkdir -p ~/projects
cp -r /mnt/c/Users/67097/Desktop/lulumarket ~/projects/
cd ~/projects/lulumarket
```

## 2. 启动依赖（PostgreSQL + Redis）

```bash
docker-compose up -d
docker ps   # 应该看到 lulumarket-pg 和 lulumarket-redis
```

## 3. 启动本地链 + 部署合约

### Terminal 1：anvil
```bash
anvil
```
保持运行不要关。

### Terminal 2：部署合约
```bash
cd ~/projects/lulumarket/contracts
forge install OpenZeppelin/openzeppelin-contracts --no-commit
forge install foundry-rs/forge-std --no-commit
forge build
forge test -vv      # 验证 Marketplace 测试全过

# 部署
export PRIVATE_KEY=0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80
forge script script/Deploy.s.sol --rpc-url http://127.0.0.1:8545 --broadcast
```

输出会包含三个合约地址，类似：
```
LuLuCoin       : 0x5FbDB2315678afecb367f032d93F642f64180aa3
LuLuNFT        : 0xe7f1725E7734CE288F8367e1Bb143E90bb3F0512
LuLuMarketplace: 0x9fE46736679d2D9a65F0992F2272dE9f3c7fa6e0
```

**把这三个地址填到** `backend/src/main/resources/application-dev.yml` 里的 `web3.contracts.*`。

## 4. 启动后端

```bash
cd ~/projects/lulumarket/backend
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

启动成功标志：
- 看到 `Started LuLuMarketApplication`
- 看到 indexer 日志 `Scanning blocks ...`

打开 http://localhost:8080/swagger-ui.html 查看 API。

## 5. 端到端流程测试

### 5.1 钱包登录（SIWE）

```bash
# 1. 获取 nonce
curl "http://localhost:8080/api/auth/nonce?address=0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266"

# 返回: {"nonce":"abc123...", "message":"Welcome to LuLuMarket!\n..."}
```

用浏览器 console + ethers.js 签名（见下文 `frontend-demo.html`），然后：

```bash
# 2. 提交签名验证
curl -X POST http://localhost:8080/api/auth/verify \
  -H "Content-Type: application/json" \
  -d '{
    "address": "0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266",
    "nonce": "abc123...",
    "signature": "0x..."
  }'

# 返回: {"token":"eyJhbGc...", "address":"...", "expiresAt":...}
```

### 5.2 铸造 NFT（直接调合约）

```bash
cast send 0xe7f1725E7734CE288F8367e1Bb143E90bb3F0512 \
  "mint(string)" "ipfs://demo-1" \
  --value 0.001ether \
  --private-key $PRIVATE_KEY \
  --rpc-url http://127.0.0.1:8545
```

几秒后，indexer 会扫到 Transfer 事件，DB 里会出现这个 NFT：

```bash
curl http://localhost:8080/api/nfts/owner/0xf39Fd6e51aad88F6F4ce6aB8827279cffFb92266
```

### 5.3 创建挂单（需要前端签名 EIP-712 typed data）

由于挂单需要用钱包对结构化数据签名，最简单的方法是用浏览器：

打开同目录下的 `frontend-demo.html`（用浏览器打开），点击对应按钮。

### 5.4 查看挂单

```bash
curl http://localhost:8080/api/listings
```

### 5.5 买家成交（直接调合约）

买家先 approve LuLuCoin 给 Marketplace，然后调用 `fillListing`。
（具体代码见 `frontend-demo.html`）

## 6. 关键日志

后端运行时观察以下日志，理解 Web3 后端的工作原理：

```
Scanning blocks [10, 209] (current head=215)         ← Indexer 扫块
Indexed 1 market events + 0 NFT transfers in [...]    ← 成功索引
NFT minted: contract=0x..., tokenId=0, owner=0x...   ← 解析到铸造
Listing created: hash=0x..., seller=0x...             ← 用户挂单
Order recorded: tx=0x..., buyer=0x...                 ← 成交事件
```

## 7. 排错

| 问题 | 解决 |
| --- | --- |
| `forge install` 卡住 | 网络问题，加代理或换源 |
| Maven 下载慢 | 配置阿里云镜像 |
| 合约地址填错 | indexer 日志会一直说 0 个事件，检查 application-dev.yml |
| 签名验证失败 | 前端构造的 message 必须和 SiweAuthService.buildMessage 完全一致 |
| EIP-712 验证失败 | 前端 typed data 的 chainId 和 verifyingContract 必须和后端配置一致 |

## 8. 查看数据

```bash
docker exec -it lulumarket-pg psql -U lulu -d lulumarket

# 然后在 psql 里：
\dt                      -- 看所有表
SELECT * FROM nfts;
SELECT * FROM listings;
SELECT * FROM orders;
SELECT * FROM index_cursors;
```
