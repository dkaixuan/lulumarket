/**
 * 合约地址 + ABI（仅核心方法，完整 ABI 应从 forge 编译产物导入）
 */

export const CONTRACTS = {
  luluCoin: process.env.NEXT_PUBLIC_LULU_COIN_ADDRESS as `0x${string}`,
  luluNft: process.env.NEXT_PUBLIC_LULU_NFT_ADDRESS as `0x${string}`,
  marketplace: process.env.NEXT_PUBLIC_MARKETPLACE_ADDRESS as `0x${string}`,
  // erc20 项目独立部署的 LuLuCoin（与 lulumarket 的可以是同一个合约也可以分开）
  erc20Coin: (process.env.NEXT_PUBLIC_ERC20_COIN_ADDRESS
    || process.env.NEXT_PUBLIC_LULU_COIN_ADDRESS) as `0x${string}`,
  // merkle-airdrop 项目部署后回填
  airdrop: process.env.NEXT_PUBLIC_AIRDROP_ADDRESS as `0x${string}` | undefined,
  airdropToken: process.env.NEXT_PUBLIC_AIRDROP_TOKEN_ADDRESS as `0x${string}` | undefined
};

export const CHAIN_ID = Number(process.env.NEXT_PUBLIC_CHAIN_ID || "31337");

// LuLuCoin ABI (核心方法 + erc20 项目用到的 mint/burn/owner)
export const luluCoinAbi = [
  {
    type: "function",
    name: "balanceOf",
    stateMutability: "view",
    inputs: [{ name: "account", type: "address" }],
    outputs: [{ type: "uint256" }]
  },
  {
    type: "function",
    name: "approve",
    stateMutability: "nonpayable",
    inputs: [
      { name: "spender", type: "address" },
      { name: "amount", type: "uint256" }
    ],
    outputs: [{ type: "bool" }]
  },
  {
    type: "function",
    name: "allowance",
    stateMutability: "view",
    inputs: [
      { name: "owner", type: "address" },
      { name: "spender", type: "address" }
    ],
    outputs: [{ type: "uint256" }]
  },
  {
    type: "function",
    name: "totalSupply",
    stateMutability: "view",
    inputs: [],
    outputs: [{ type: "uint256" }]
  },
  {
    type: "function",
    name: "name",
    stateMutability: "view",
    inputs: [],
    outputs: [{ type: "string" }]
  },
  {
    type: "function",
    name: "symbol",
    stateMutability: "view",
    inputs: [],
    outputs: [{ type: "string" }]
  },
  {
    type: "function",
    name: "decimals",
    stateMutability: "view",
    inputs: [],
    outputs: [{ type: "uint8" }]
  },
  {
    type: "function",
    name: "owner",
    stateMutability: "view",
    inputs: [],
    outputs: [{ type: "address" }]
  },
  {
    type: "function",
    name: "mint",
    stateMutability: "nonpayable",
    inputs: [{ name: "amount", type: "uint256" }],
    outputs: []
  },
  {
    type: "function",
    name: "burn",
    stateMutability: "nonpayable",
    inputs: [{ name: "amount", type: "uint256" }],
    outputs: []
  },
  {
    type: "event",
    name: "Transfer",
    inputs: [
      { name: "from", type: "address", indexed: true },
      { name: "to", type: "address", indexed: true },
      { name: "value", type: "uint256", indexed: false }
    ]
  }
] as const;

// LuLuNFT ABI
export const luluNftAbi = [
  {
    type: "function",
    name: "mint",
    stateMutability: "payable",
    inputs: [{ name: "uri", type: "string" }],
    outputs: [{ name: "tokenId", type: "uint256" }]
  },
  {
    type: "function",
    name: "ownerOf",
    stateMutability: "view",
    inputs: [{ name: "tokenId", type: "uint256" }],
    outputs: [{ type: "address" }]
  },
  {
    type: "function",
    name: "setApprovalForAll",
    stateMutability: "nonpayable",
    inputs: [
      { name: "operator", type: "address" },
      { name: "approved", type: "bool" }
    ],
    outputs: []
  },
  {
    type: "function",
    name: "isApprovedForAll",
    stateMutability: "view",
    inputs: [
      { name: "owner", type: "address" },
      { name: "operator", type: "address" }
    ],
    outputs: [{ type: "bool" }]
  },
  {
    type: "function",
    name: "tokenURI",
    stateMutability: "view",
    inputs: [{ name: "tokenId", type: "uint256" }],
    outputs: [{ type: "string" }]
  },
  {
    type: "function",
    name: "mintFee",
    stateMutability: "view",
    inputs: [],
    outputs: [{ type: "uint256" }]
  }
] as const;

// LuLuMarketplace ABI
export const marketplaceAbi = [
  {
    type: "function",
    name: "fillListing",
    stateMutability: "nonpayable",
    inputs: [
      {
        name: "listing",
        type: "tuple",
        components: [
          { name: "seller", type: "address" },
          { name: "nftContract", type: "address" },
          { name: "tokenId", type: "uint256" },
          { name: "priceToken", type: "address" },
          { name: "priceAmount", type: "uint256" },
          { name: "expiresAt", type: "uint256" },
          { name: "salt", type: "bytes32" }
        ]
      },
      { name: "signature", type: "bytes" }
    ],
    outputs: []
  },
  {
    type: "function",
    name: "cancelListing",
    stateMutability: "nonpayable",
    inputs: [
      {
        name: "listing",
        type: "tuple",
        components: [
          { name: "seller", type: "address" },
          { name: "nftContract", type: "address" },
          { name: "tokenId", type: "uint256" },
          { name: "priceToken", type: "address" },
          { name: "priceAmount", type: "uint256" },
          { name: "expiresAt", type: "uint256" },
          { name: "salt", type: "bytes32" }
        ]
      }
    ],
    outputs: []
  }
] as const;

// LLCAirDrop ABI
export const airdropAbi = [
  {
    type: "function",
    name: "claim",
    stateMutability: "nonpayable",
    inputs: [
      { name: "account", type: "address" },
      { name: "amount", type: "uint256" },
      { name: "merkleProof", type: "bytes32[]" }
    ],
    outputs: []
  },
  {
    type: "function",
    name: "hasClaimed",
    stateMutability: "view",
    inputs: [{ name: "account", type: "address" }],
    outputs: [{ type: "bool" }]
  },
  {
    type: "function",
    name: "getMerkleRoot",
    stateMutability: "view",
    inputs: [],
    outputs: [{ type: "bytes32" }]
  },
  {
    type: "event",
    name: "LLCAirDrop__Claimed",
    inputs: [
      { name: "account", type: "address", indexed: false },
      { name: "amount", type: "uint256", indexed: false }
    ]
  }
] as const;
