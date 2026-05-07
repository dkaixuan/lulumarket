"use client";

import { useState } from "react";
import { useAccount, useReadContract, useWriteContract } from "wagmi";
import { CONTRACTS, luluCoinAbi, marketplaceAbi } from "@/lib/contracts";
import { Listing } from "@/types";
import { formatTokenAmount, shortAddress } from "@/lib/utils";
import toast from "react-hot-toast";
import { ShoppingCart } from "lucide-react";

export function ListingCard({ listing }: { listing: Listing }) {
  const { address, isConnected } = useAccount();
  const [buying, setBuying] = useState(false);

  const { data: allowance } = useReadContract({
    address: CONTRACTS.luluCoin,
    abi: luluCoinAbi,
    functionName: "allowance",
    args: address ? [address, CONTRACTS.marketplace] : undefined,
    query: { enabled: !!address }
  });

  const { writeContractAsync } = useWriteContract();

  const handleBuy = async () => {
    if (!isConnected || !address) {
      toast.error("Please connect wallet");
      return;
    }
    setBuying(true);

    try {
      const priceAmount = BigInt(listing.priceAmount);

      // 1. 如果 allowance 不够，先 approve
      if (!allowance || allowance < priceAmount) {
        toast.loading("Approving LuLuCoin...", { id: "approve" });
        await writeContractAsync({
          address: CONTRACTS.luluCoin,
          abi: luluCoinAbi,
          functionName: "approve",
          args: [CONTRACTS.marketplace, priceAmount]
        });
        toast.success("Approved", { id: "approve" });
      }

      // 2. fillListing
      toast.loading("Filling listing...", { id: "fill" });
      await writeContractAsync({
        address: CONTRACTS.marketplace,
        abi: marketplaceAbi,
        functionName: "fillListing",
        args: [
          {
            seller: listing.seller as `0x${string}`,
            nftContract: listing.nftContract as `0x${string}`,
            tokenId: BigInt(listing.tokenId),
            priceToken: listing.priceToken as `0x${string}`,
            priceAmount,
            expiresAt: BigInt(Math.floor(new Date(listing.expiresAt).getTime() / 1000)),
            salt: listing.salt as `0x${string}`
          },
          listing.signature as `0x${string}`
        ]
      });
      toast.success("Purchase successful! Indexer will pick it up shortly.", { id: "fill" });
    } catch (e: any) {
      toast.error(e?.shortMessage || e?.message || "Purchase failed", { id: "fill" });
    } finally {
      setBuying(false);
    }
  };

  return (
    <div className="border border-gray-200 dark:border-gray-800 rounded-2xl p-4 bg-white/50 dark:bg-black/20 hover:shadow-lg transition-shadow">
      <div className="aspect-square bg-gradient-to-br from-brand-light to-brand-dark rounded-xl mb-3 flex items-center justify-center text-white text-6xl font-bold">
        #{listing.tokenId}
      </div>
      <div className="space-y-1">
        <div className="text-xs text-gray-500 truncate">
          {shortAddress(listing.nftContract)}
        </div>
        <div className="font-semibold">Token #{listing.tokenId}</div>
        <div className="text-sm text-gray-600 dark:text-gray-400">
          Seller: {shortAddress(listing.seller)}
        </div>
        <div className="flex justify-between items-center mt-3">
          <div>
            <div className="text-xs text-gray-500">Price</div>
            <div className="text-lg font-bold text-brand">
              {formatTokenAmount(listing.priceAmount)} LLC
            </div>
          </div>
          <button
            onClick={handleBuy}
            disabled={buying || !isConnected}
            className="flex items-center gap-1 px-3 py-2 text-sm font-medium rounded-xl bg-brand text-white hover:bg-brand-dark disabled:opacity-50"
          >
            <ShoppingCart className="w-4 h-4" />
            {buying ? "..." : "Buy"}
          </button>
        </div>
      </div>
    </div>
  );
}
