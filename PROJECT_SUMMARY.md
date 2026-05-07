# LuLuMarket 项目总结

## 已完成的文件清单

### 智能合约（contracts/）
- `foundry.toml` —— Foundry 配置
- `src/LuLuCoin.sol` —— ERC20 支付代币
- `src/LuLuNFT.sol` —— ERC721 NFT（公开付费铸造）
- `src/LuLuMarketplace.sol` —— **核心**：链下挂单 + 链上结算（EIP-712 + ReentrancyGuard）
- `test/LuLuMarketplaceTest.t.sol` —— 5 个测试覆盖核心场景
- `script/Deploy.s.sol` —— 一键部署三个合约

### 后端 - 基础设施
- `pom.xml` —— Maven 依赖（web3j、JWT、Resilience4j、Flyway）
- `src/main/resources/application.yml` —— 主配置
- `src/main/resources/application-dev.yml` —— 开发环境配置
- `src/main/resources/db/migration/V1__init.sql` —— 完整数据库 schema
- `docker-compose.yml` —— PostgreSQL + Redis
- `LuLuMarketApplication.java` —— Spring Boot 启动类

### 后端 - Web3 核心模块（重点）

#### 1. SIWE 钱包登录（auth/）
- `AuthController` —— `/api/auth/nonce` 和 `/api/auth/verify`
- `service/NonceService` —— 一次性 nonce 生成/消费，防签名重放
- `service/JwtService` —— JWT 颁发/解析
- `service/SiweAuthService` —— 签名恢复 + 验证
- `JwtAuthFilter` —— 请求拦截 + Spring Security 集成

#### 2. EIP-712 结构化签名（listing/）
- `service/Eip712Verifier` —— **核心**：手动实现 EIP-712 hash 计算和签名验证
  - 完全对照 Solidity 合约的 `_hashListing` 实现
  - DOMAIN_TYPEHASH + LISTING_TYPEHASH + 0x1901 前缀
  - keccak256 + ECDSA recover
- `service/ListingService` —— 挂单创建（含签名验证）
- `ListingController` —— 挂单 API

#### 3. 链上事件 Indexer（indexer/）—— 项目灵魂
- `service/BlockScannerService` —— **核心**：扫块 + 游标 + SAFE_DEPTH + 批处理 + 事务
- `service/CursorService` —— 游标管理（断点续传）
- `service/ReorgHandler` —— 链重组检测 + 自动恢复
- `parser/EventTopics` —— 事件签名 hash 常量
- `parser/MarketEventParser` —— 解析 ListingFilled / ListingCancelled
- `parser/Erc721EventParser` —— 解析 ERC721 Transfer

#### 4. 区块链交互层（blockchain/）
- `service/Web3Service` —— web3j 调用封装
- `service/NonceManager` —— **核心**：Redis 原子递增分配 nonce，支持高并发交易

#### 5. 业务实体
- `user/` —— 用户档案（地址即身份）
- `nft/` —— NFT 元数据 + 查询
- `order/` —— 成交订单（由 indexer 写入）

#### 6. 工具与配置
- `common/util/SignatureUtils` —— ECDSA 签名恢复（personal_sign + EIP-712）
- `common/util/AddressUtils` —— 地址校验/标准化
- `common/exception/*` —— 全局异常处理
- `config/Web3Config` —— 链配置（chainId、RPC、合约地址、indexer 参数）
- `config/SecurityConfig` —— Spring Security + JWT
- `config/AppConfig` —— 通用 Bean

### 文档
- `README.md` —— 项目概览
- `STARTUP.md` —— 详细启动步骤（5 个终端 + 端到端验证）
- `PROJECT_SUMMARY.md` —— 本文档
- `.env.example` —— 环境变量模板
- `.gitignore`

## Web3 涉及的所有要点 ✅ 实现状态

| 类别 | 要点 | 状态 |
| --- | --- | --- |
| **认证** | 钱包签名登录（SIWE） | ✅ 完整实现 |
| | EIP-712 结构化签名 | ✅ 完整实现（含 hash 计算） |
| | nonce 防重放 | ✅ 完整实现 |
| | JWT 颁发 | ✅ 完整实现 |
| **链上交互** | 合约调用（读 + 写） | ✅ Web3Service |
| | Nonce 管理 | ✅ Redis 原子递增 |
| | 多 RPC 节点容灾 | 🟡 配置层支持，未实现自动切换 |
| | Gas 价格估算 | 🟡 留 TODO |
| | 私钥签名（KMS/HSM） | 🟡 留 TODO，开发用 cast 命令行 |
| | 交易广播 + 重试 | 🟡 框架已搭好（Resilience4j） |
| **索引** | 扫块 + 游标 | ✅ 完整实现 |
| | 批量拉取 logs | ✅ batchSize 配置 |
| | Reorg 处理 | ✅ 完整实现（每分钟检测） |
| | 事件解析（ERC721/Marketplace） | ✅ 完整实现 |
| | 幂等保存 | ✅ DB 唯一索引 |
| **业务** | NFT 元数据 | ✅ 实体 + 查询 |
| | 链下挂单 | ✅ 完整实现 |
| | 链上撮合 | ✅ 合约层实现 |
| | 拍卖系统 | ❌ 留 TODO |
| | 版税计算 | 🟡 合约层支持 platform fee |
| **安全** | 签名验证 | ✅ |
| | 防重放 | ✅ nonce + salt |
| | OFAC 制裁名单 | ❌ 留 TODO |
| | 洗售检测 | ❌ 留 TODO |
| | API 限流 | 🟡 Resilience4j 配置就绪 |
| **基础设施** | RPC 节点 | ✅ Web3Config |
| | 缓存层 | ✅ Redis |
| | Kafka 事件分发 | ❌ 留 TODO |
| | 搜索（ES） | ❌ 留 TODO |
| **运维** | 监控指标 | 🟡 Actuator + Prometheus 已开 |
| | 测试网/主网切换 | ✅ application-{env}.yml |

## 下一步可以做的事

### 短期（让项目"动起来"）
1. **跑通端到端流程**：按 `STARTUP.md` 启动后跑一遍铸造 → 挂单 → 成交
2. **写一个最小前端**：用 wagmi + viem 演示完整流程（特别是 EIP-712 签名）
3. **完善 NFT 元数据**：实现 IPFS metadata 拉取（`MetadataFetcher`）

### 中期（生产级特性）
4. **加 Kafka**：把 indexer 解析出的事件发到 Kafka，多消费者订阅
5. **加通知**：成交后给买卖双方发邮件/推送
6. **拍卖系统**：英式拍卖 + 自动结算定时任务
7. **WashTradeDetector**：基于地址关系图检测刷量

### 长期（工程化）
8. **完整测试覆盖**：Testcontainers 集成测试 + anvil 真链测试
9. **Docker 化后端**：Dockerfile + 部署到 k8s
10. **监控面板**：Grafana 看 indexer 滞后、RPC 错误率
11. **AWS KMS 集成**：替换本地私钥

## 学习这份代码的推荐顺序

1. **从合约入手**：`LuLuMarketplace.sol` —— 看链下挂单怎么在链上结算
2. **看 SIWE 登录**：`SiweAuthService` + `SignatureUtils.ecrecoverPersonalSign`
3. **看 EIP-712 验证**：`Eip712Verifier` —— 手动实现，理解每一行
4. **重点看 Indexer**：`BlockScannerService` 是 Web3 后端的核心模式
5. **看 Reorg 处理**：`ReorgHandler` —— 大多数 Web3 教程都跳过这块
6. **看 Nonce 管理**：`NonceManager` —— 高并发交易的关键

## 简历里怎么写

> **LuLuMarket** | 全栈 Web3 NFT 市场 | Solidity + Java/Spring Boot + Foundry
>
> 自主设计与实现端到端 NFT 交易市场，覆盖智能合约、生产级后端、链上索引器
> - **合约**：Solidity + Foundry，实现 EIP-712 链下挂单 + 链上结算（Marketplace）+ ReentrancyGuard
> - **签名**：手动实现 SIWE 登录、EIP-712 typed data 验证、ECDSA recover、nonce 防重放
> - **Indexer**：扫块 + 游标 + 12 区块确认 + 批处理 + 事务原子性 + Reorg 自动恢复
> - **Nonce 管理**：Redis 原子递增分配，支持高并发交易广播
> - 单元测试覆盖合约关键路径，Spring Security + JWT 集成钱包认证

---

**这就是一个真实可用的 Web3 后端项目骨架**。剩下的是按业务需求往里填具体逻辑。
