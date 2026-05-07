"use client";

import { Nft } from "@/types";
import { ipfsToHttp, shortAddress } from "@/lib/utils";

export function NftCard({ nft, onSell }: { nft: Nft; onSell?: () => void }) {
  const img = ipfsToHttp(nft.imageUrl || nft.metadataUri);

  return (
    <div className="border border-gray-200 dark:border-gray-800 rounded-2xl p-4 bg-white/50 dark:bg-black/20">
      <div className="aspect-square bg-gradient-to-br from-purple-300 to-pink-400 rounded-xl mb-3 flex items-center justify-center text-white text-6xl font-bold overflow-hidden">
        {img ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={img} alt={`#${nft.tokenId}`} className="w-full h-full object-cover" />
        ) : (
          <span>#{nft.tokenId}</span>
        )}
      </div>
      <div className="space-y-1">
        <div className="text-xs text-gray-500 truncate">
          {shortAddress(nft.contract)}
        </div>
        <div className="font-semibold">{nft.name || `Token #${nft.tokenId}`}</div>
        <div className="text-sm text-gray-600 dark:text-gray-400">
          Owner: {shortAddress(nft.owner)}
        </div>
        {onSell && (
          <button
            onClick={onSell}
            className="w-full mt-2 px-3 py-2 text-sm font-medium rounded-xl bg-brand text-white hover:bg-brand-dark"
          >
            List for Sale
          </button>
        )}
      </div>
    </div>
  );
}
