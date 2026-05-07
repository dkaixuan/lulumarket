// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "forge-std/Test.sol";
import {LuLuCoin} from "../src/LuLuCoin.sol";
import {LuLuNFT} from "../src/LuLuNFT.sol";
import {LuLuMarketplace} from "../src/LuLuMarketplace.sol";

contract LuLuMarketplaceTest is Test {
    LuLuCoin coin;
    LuLuNFT nft;
    LuLuMarketplace market;

    address admin = vm.addr(1);
    uint256 sellerKey = 2;
    address seller = vm.addr(sellerKey);
    address buyer = vm.addr(3);
    address feeRecipient = vm.addr(4);

    function setUp() public {
        vm.startPrank(admin);
        coin = new LuLuCoin(admin);
        nft = new LuLuNFT(admin);
        market = new LuLuMarketplace(admin, feeRecipient);
        vm.stopPrank();

        // 给卖家铸一个 NFT
        vm.deal(seller, 10 ether);
        vm.prank(seller);
        nft.mint{value: 0.001 ether}("ipfs://demo");

        // 给买家发点 LuLuCoin
        vm.prank(admin);
        coin.transfer(buyer, 1000 ether);

        // 卖家批准 marketplace 转移 NFT
        vm.prank(seller);
        nft.setApprovalForAll(address(market), true);

        // 买家批准 marketplace 扣 LuLuCoin
        vm.prank(buyer);
        coin.approve(address(market), type(uint256).max);
    }

    function testFillListing_HappyPath() public {
        LuLuMarketplace.Listing memory listing = LuLuMarketplace.Listing({
            seller: seller,
            nftContract: address(nft),
            tokenId: 0,
            priceToken: address(coin),
            priceAmount: 100 ether,
            expiresAt: block.timestamp + 1 days,
            salt: bytes32(uint256(123))
        });

        bytes32 hash = market.hashListing(listing);
        bytes memory sig = _sign(sellerKey, hash);

        // 买家调用 fillListing
        vm.prank(buyer);
        market.fillListing(listing, sig);

        // 验证 NFT 已转移
        assertEq(nft.ownerOf(0), buyer);

        // 验证 LuLuCoin 转移正确（97.5% 给卖家，2.5% 给平台）
        assertEq(coin.balanceOf(seller), 97.5 ether);
        assertEq(coin.balanceOf(feeRecipient), 2.5 ether);
        assertEq(coin.balanceOf(buyer), 900 ether);
    }

    function testFillListing_RevertIfExpired() public {
        LuLuMarketplace.Listing memory listing = _defaultListing();
        listing.expiresAt = block.timestamp - 1;

        bytes32 hash = market.hashListing(listing);
        bytes memory sig = _sign(sellerKey, hash);

        vm.prank(buyer);
        vm.expectRevert("listing expired");
        market.fillListing(listing, sig);
    }

    function testFillListing_RevertIfBadSignature() public {
        LuLuMarketplace.Listing memory listing = _defaultListing();
        bytes32 hash = market.hashListing(listing);
        bytes memory sig = _sign(99, hash); // 错的私钥

        vm.prank(buyer);
        vm.expectRevert("invalid signature");
        market.fillListing(listing, sig);
    }

    function testFillListing_RevertIfDoubleFill() public {
        LuLuMarketplace.Listing memory listing = _defaultListing();
        bytes32 hash = market.hashListing(listing);
        bytes memory sig = _sign(sellerKey, hash);

        vm.prank(buyer);
        market.fillListing(listing, sig);

        vm.prank(buyer);
        vm.expectRevert("listing already filled");
        market.fillListing(listing, sig);
    }

    function testCancelListing() public {
        LuLuMarketplace.Listing memory listing = _defaultListing();
        bytes32 hash = market.hashListing(listing);
        bytes memory sig = _sign(sellerKey, hash);

        vm.prank(seller);
        market.cancelListing(listing);

        vm.prank(buyer);
        vm.expectRevert("listing cancelled");
        market.fillListing(listing, sig);
    }

    function _defaultListing() internal view returns (LuLuMarketplace.Listing memory) {
        return LuLuMarketplace.Listing({
            seller: seller,
            nftContract: address(nft),
            tokenId: 0,
            priceToken: address(coin),
            priceAmount: 100 ether,
            expiresAt: block.timestamp + 1 days,
            salt: bytes32(uint256(456))
        });
    }

    function _sign(uint256 privateKey, bytes32 hash) internal pure returns (bytes memory) {
        (uint8 v, bytes32 r, bytes32 s) = vm.sign(privateKey, hash);
        return abi.encodePacked(r, s, v);
    }
}
