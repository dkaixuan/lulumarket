import { CHAIN_ID, CONTRACTS } from "./contracts";

/**
 * EIP-712 类型定义：必须和 LuLuMarketplace.sol 完全一致
 */
export const LISTING_DOMAIN = {
  name: "LuLuMarketplace",
  version: "1",
  chainId: CHAIN_ID,
  verifyingContract: CONTRACTS.marketplace
} as const;

export const LISTING_TYPES = {
  Listing: [
    { name: "seller", type: "address" },
    { name: "nftContract", type: "address" },
    { name: "tokenId", type: "uint256" },
    { name: "priceToken", type: "address" },
    { name: "priceAmount", type: "uint256" },
    { name: "expiresAt", type: "uint256" },
    { name: "salt", type: "bytes32" }
  ]
} as const;

export type ListingMessage = {
  seller: `0x${string}`;
  nftContract: `0x${string}`;
  tokenId: bigint;
  priceToken: `0x${string}`;
  priceAmount: bigint;
  expiresAt: bigint;
  salt: `0x${string}`;
};

/**
 * 生成一个随机的 32 字节 salt（防止同一挂单被重放）
 */
export function randomSalt(): `0x${string}` {
  const arr = new Uint8Array(32);
  crypto.getRandomValues(arr);
  return ("0x" + Array.from(arr).map(b => b.toString(16).padStart(2, "0")).join("")) as `0x${string}`;
}
