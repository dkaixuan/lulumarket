// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

// Foundry 的部署脚本本质上也是一份合约：继承 Script 后由 `forge script` 执行。
// 类比 Java：相当于一个带 main 方法的可执行类，被 mvn exec:java 调起来。
import {Script} from "forge-std/Script.sol";
import {LuLuCoin} from "../src/LuLuCoin.sol";

/// @notice 部署脚本入口：从环境变量读取 owner，然后用 owner 私钥签名部署 LuLuCoin。
contract DeployLuLuCoin is Script {
    /// @dev `forge script` 会调用 run()。`vm` 是 Foundry 注入的全局对象，提供环境变量、广播、模拟等能力。
    function run() external returns (LuLuCoin luluCoin) {
        // 从 .env 读取 owner 私钥与地址，对应 contracts/.env 里的 OWNER_PRIVATE_KEY / OWNER_ADDRESS。
        uint256 ownerPrivateKey = vm.envUint("OWNER_PRIVATE_KEY");
        address ownerAddress = vm.envAddress("OWNER_ADDRESS");

        // startBroadcast/stopBroadcast 之间的状态变更会被打包成真实交易并广播到 RPC。
        // 类比 Spring 的 @Transactional：进入临界区 -> 发交易 -> 退出。
        vm.startBroadcast(ownerPrivateKey);
        luluCoin = new LuLuCoin(ownerAddress); // `new` 在链上部署一份新合约
        vm.stopBroadcast();
    }
}
