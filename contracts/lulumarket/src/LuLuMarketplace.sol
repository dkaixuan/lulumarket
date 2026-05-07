// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import {IERC20} from "@openzeppelin/contracts/token/ERC20/IERC20.sol";
import {IERC721} from "@openzeppelin/contracts/token/ERC721/IERC721.sol";
import {Ownable} from "@openzeppelin/contracts/access/Ownable.sol";
import {EIP712} from "@openzeppelin/contracts/utils/cryptography/EIP712.sol";
import {ECDSA} from "@openzeppelin/contracts/utils/cryptography/ECDSA.sol";
import {ReentrancyGuard} from "@openzeppelin/contracts/utils/ReentrancyGuard.sol";

/// @title LuLuMarketplace - NFT 市场（链下挂单 + 链上结算）
/// @notice 卖家在链下用钱包对挂单签名（不付 gas），买家上链调用 fillListing 完成成交
/// @dev 使用 EIP-712 typed data 签名，符合 OpenSea Seaport 简化模式
contract LuLuMarketplace is EIP712, Ownable, ReentrancyGuard {
    using ECDSA for bytes32;

    /// @dev EIP-712 typed data 结构
    struct Listing {
        address seller;
        address nftContract;
        uint256 tokenId;
        address priceToken;   // ERC20 代币地址（用 LuLuCoin）
        uint256 priceAmount;
        uint256 expiresAt;
        bytes32 salt;
    }

    bytes32 private constant LISTING_TYPEHASH = keccak256(
        "Listing(address seller,address nftContract,uint256 tokenId,address priceToken,uint256 priceAmount,uint256 expiresAt,bytes32 salt)"
    );

    /// @notice 挂单是否被取消（key = listingHash）
    mapping(bytes32 => bool) public cancelled;

    /// @notice 挂单是否已成交（防止重复成交）
    mapping(bytes32 => bool) public filled;

    /// @notice 平台手续费（基点，10000 = 100%），默认 2.5%
    uint16 public platformFeeBps = 250;

    /// @notice 平台手续费接收地址
    address public feeRecipient;

    event ListingFilled(
        bytes32 indexed listingHash,
        address indexed seller,
        address indexed buyer,
        address nftContract,
        uint256 tokenId,
        address priceToken,
        uint256 priceAmount,
        uint256 platformFee
    );

    event ListingCancelled(bytes32 indexed listingHash, address indexed seller);

    constructor(address initialOwner, address _feeRecipient)
        EIP712("LuLuMarketplace", "1")
        Ownable(initialOwner)
    {
        feeRecipient = _feeRecipient;
    }

    /// @notice 买家调用：用卖家的链下签名完成成交
    /// @param listing 挂单结构
    /// @param signature 卖家对挂单 EIP-712 hash 的签名
    function fillListing(Listing calldata listing, bytes calldata signature) external nonReentrant {
        require(block.timestamp <= listing.expiresAt, "listing expired");

        bytes32 listingHash = _hashListing(listing);
        require(!cancelled[listingHash], "listing cancelled");
        require(!filled[listingHash], "listing already filled");

        // 验证签名
        address recovered = listingHash.recover(signature);
        require(recovered == listing.seller, "invalid signature");

        // 标记成交（防重入 + 防重复成交）
        filled[listingHash] = true;

        // 计算费用
        uint256 platformFee = (listing.priceAmount * platformFeeBps) / 10000;
        uint256 sellerAmount = listing.priceAmount - platformFee;

        // 1. 买家付钱：先转给卖家
        IERC20(listing.priceToken).transferFrom(msg.sender, listing.seller, sellerAmount);

        // 2. 平台手续费
        if (platformFee > 0) {
            IERC20(listing.priceToken).transferFrom(msg.sender, feeRecipient, platformFee);
        }

        // 3. NFT 转移给买家（要求卖家先 approve 本合约）
        IERC721(listing.nftContract).transferFrom(listing.seller, msg.sender, listing.tokenId);

        emit ListingFilled(
            listingHash,
            listing.seller,
            msg.sender,
            listing.nftContract,
            listing.tokenId,
            listing.priceToken,
            listing.priceAmount,
            platformFee
        );
    }

    /// @notice 卖家取消挂单（链上记录，indexer 监听到后将链下状态置为 CANCELLED）
    function cancelListing(Listing calldata listing) external {
        require(msg.sender == listing.seller, "not seller");
        bytes32 listingHash = _hashListing(listing);
        require(!filled[listingHash], "already filled");
        cancelled[listingHash] = true;
        emit ListingCancelled(listingHash, msg.sender);
    }

    /// @notice 计算挂单的 EIP-712 hash（前端、后端、合约必须算出一样的值）
    function hashListing(Listing calldata listing) external view returns (bytes32) {
        return _hashListing(listing);
    }

    function _hashListing(Listing calldata listing) internal view returns (bytes32) {
        return _hashTypedDataV4(
            keccak256(
                abi.encode(
                    LISTING_TYPEHASH,
                    listing.seller,
                    listing.nftContract,
                    listing.tokenId,
                    listing.priceToken,
                    listing.priceAmount,
                    listing.expiresAt,
                    listing.salt
                )
            )
        );
    }

    function setPlatformFeeBps(uint16 newBps) external onlyOwner {
        require(newBps <= 1000, "fee too high"); // 最高 10%
        platformFeeBps = newBps;
    }

    function setFeeRecipient(address newRecipient) external onlyOwner {
        feeRecipient = newRecipient;
    }
}
