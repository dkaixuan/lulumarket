export type Listing = {
  id: number;
  listingHash: string;
  seller: string;
  nftContract: string;
  tokenId: string;
  priceToken: string;
  priceAmount: string;
  salt: string;
  signature: string;
  expiresAt: string;
  status: "ACTIVE" | "FILLED" | "CANCELLED" | "EXPIRED";
  createdAt: string;
};

export type Nft = {
  id: number;
  contract: string;
  tokenId: string;
  owner: string;
  name?: string;
  description?: string;
  imageUrl?: string;
  metadataUri?: string;
  attributes?: string;
  rarityScore?: number;
  lastUpdated?: string;
};

export type OrderRecord = {
  id: number;
  listingId?: number;
  listingHash?: string;
  buyer: string;
  seller: string;
  txHash: string;
  logIndex: number;
  blockNumber: number;
  nftContract: string;
  tokenId: string;
  priceAmount: string;
  platformFee?: string;
  status: "PENDING" | "CONFIRMED" | "REORGED";
  createdAt: string;
};

export type Page<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
};
