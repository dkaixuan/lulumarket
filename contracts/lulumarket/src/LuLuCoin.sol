// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import {ERC20} from "@openzeppelin/contracts/token/ERC20/ERC20.sol";
import {Ownable} from "@openzeppelin/contracts/access/Ownable.sol";

/// @title LuLuCoin - 平台支付代币
/// @notice 用于在 LuLuMarketplace 里购买 NFT 的支付代币
contract LuLuCoin is ERC20, Ownable {
    constructor(address initialOwner) ERC20("LuLuCoin", "LLC") Ownable(initialOwner) {
        _mint(initialOwner, 1_000_000 ether);
    }

    function mint(address to, uint256 amount) external onlyOwner {
        _mint(to, amount);
    }
}
