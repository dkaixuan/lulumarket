"use client";

import { useState } from "react";
import { useAccount, useReadContract, useWriteContract, useWaitForTransactionReceipt } from "wagmi";
import { CONTRACTS, luluNftAbi } from "@/lib/contracts";
import toast from "react-hot-toast";
import { Loader2 } from "lucide-react";

export default function MintPage() {
  const { isConnected } = useAccount();
  const [uri, setUri] = useState("ipfs://demo-nft-uri");

  const { data: mintFee } = useReadContract({
    address: CONTRACTS.luluNft,
    abi: luluNftAbi,
    functionName: "mintFee"
  });

  const { writeContract, data: hash, isPending } = useWriteContract();

  const { isLoading: isConfirming, isSuccess } = useWaitForTransactionReceipt({ hash });

  const handleMint = () => {
    if (!isConnected) {
      toast.error("Please connect wallet");
      return;
    }
    writeContract({
      address: CONTRACTS.luluNft,
      abi: luluNftAbi,
      functionName: "mint",
      args: [uri],
      value: mintFee ?? 1_000_000_000_000_000n
    });
  };

  return (
    <div className="max-w-md mx-auto">
      <h1 className="text-3xl font-bold mb-6">Mint a NFT</h1>

      <div className="space-y-4 border border-gray-200 dark:border-gray-800 rounded-2xl p-6 bg-white/50 dark:bg-black/20">
        <div>
          <label className="block text-sm font-medium mb-2">Metadata URI</label>
          <input
            type="text"
            value={uri}
            onChange={e => setUri(e.target.value)}
            placeholder="ipfs://..."
            className="w-full px-3 py-2 rounded-xl border border-gray-300 dark:border-gray-700 bg-white dark:bg-black"
          />
          <p className="text-xs text-gray-500 mt-1">
            Should point to a JSON file with name/description/image.
          </p>
        </div>

        <div className="text-sm text-gray-600 dark:text-gray-400">
          Mint fee: {mintFee ? `${Number(mintFee) / 1e18} ETH` : "..."}
        </div>

        <button
          onClick={handleMint}
          disabled={!isConnected || isPending || isConfirming}
          className="w-full px-4 py-3 rounded-xl bg-brand text-white font-medium hover:bg-brand-dark disabled:opacity-50 flex items-center justify-center gap-2"
        >
          {(isPending || isConfirming) && <Loader2 className="w-4 h-4 animate-spin" />}
          {isPending ? "Confirm in wallet..." :
            isConfirming ? "Mining..." :
            isSuccess ? "Minted! Check My Profile" :
            "Mint NFT"}
        </button>

        {hash && (
          <div className="text-xs text-gray-500 break-all">
            Tx hash: {hash}
          </div>
        )}
      </div>
    </div>
  );
}
