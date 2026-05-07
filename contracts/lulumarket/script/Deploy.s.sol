// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import {Script, console} from "forge-std/Script.sol";
import {LuLuCoin} from "../src/LuLuCoin.sol";
import {LuLuNFT} from "../src/LuLuNFT.sol";
import {LuLuMarketplace} from "../src/LuLuMarketplace.sol";

contract Deploy is Script {
    function run() external {
        uint256 deployerKey = vm.envUint("PRIVATE_KEY");
        address deployer = vm.addr(deployerKey);

        vm.startBroadcast(deployerKey);

        LuLuCoin coin = new LuLuCoin(deployer);
        LuLuNFT nft = new LuLuNFT(deployer);
        LuLuMarketplace market = new LuLuMarketplace(deployer, deployer);

        vm.stopBroadcast();

        console.log("LuLuCoin       :", address(coin));
        console.log("LuLuNFT        :", address(nft));
        console.log("LuLuMarketplace:", address(market));
    }
}
