/**
 * 注册到左侧栏的项目列表。后续每加一个 demo 在这里加一项即可。
 */
export type ProjectMeta = {
  slug: string;
  name: string;
  description: string;
  href: string;
};

export const PROJECTS: ProjectMeta[] = [
  {
    slug: "lulumarket",
    name: "LuLuMarket",
    description: "ERC721 NFT 市场（链下挂单 + 链上撮合）",
    href: "/projects/lulumarket"
  },
  {
    slug: "erc20",
    name: "ERC20 Mint",
    description: "LuLuCoin：onlyOwner 铸造/销毁的最小 ERC20",
    href: "/projects/erc20"
  },
  {
    slug: "merkle-airdrop",
    name: "Merkle Airdrop",
    description: "白名单空投：链下 Merkle 树 + 链上 proof 验证",
    href: "/projects/merkle-airdrop"
  }
];
