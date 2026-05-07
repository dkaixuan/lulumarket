"use client";

import { useState } from "react";
import { useAccount, useSignTypedData, useReadContract, useWriteContract } from "wagmi";
import { parseUnits } from "viem";
import { CONTRACTS, luluNftAbi } from "@/lib/contracts";
import { LISTING_DOMAIN, LISTING_TYPES, randomSalt } from "@/lib/eip712";
import { api } from "@/lib/api";
import toast from "react-hot-toast";
import { Loader2 } from "lucide-react";

/**
 * 创建挂单页面
 *
 * <p>核心：</p>
 * <ol>
 *   <li>用户填表（NFT 合约、tokenId、价格）</li>
 *   <li>检查 NFT 是否已 approve 给 Marketplace（没有则提示先授权）</li>
 *   <li>调钱包对 EIP-712 typed data 签名（不上链，0 gas）</li>
 *   <li>把签名 + 挂单内容发到后端</li>
 *   <li>后端验证签名并入库</li>
 * </ol>
 */
export default function CreateListingPage() {
  const { address, isConnected } = useAccount();
  const { signTypedDataAsync } = useSignTypedData();
  const { writeContractAsync } = useWriteContract();

  const [tokenId, setTokenId] = useState("0");
  const [price, setPrice] = useState("100");
  const [days, setDays] = useState("7");
  const [submitting, setSubmitting] = useState(false);

  const { data: isApproved } = useReadContract({
    address: CONTRACTS.luluNft,
    abi: luluNftAbi,
    functionName: "isApprovedForAll",
    args: address ? [address, CONTRACTS.marketplace] : undefined,
    query: { enabled: !!address }
  });

  const handleApprove = async () => {
    try {
      toast.loading("Approving NFT contract...", { id: "approve" });
      await writeContractAsync({
        address: CONTRACTS.luluNft,
        abi: luluNftAbi,
        functionName: "setApprovalForAll",
        args: [CONTRACTS.marketplace, true]
      });
      toast.success("Approved! Now you can list.", { id: "approve" });
    } catch (e: any) {
      toast.error(e?.shortMessage || "Approve failed", { id: "approve" });
    }
  };

  const handleList = async () => {
    if (!address) return;
    if (!isApproved) {
      toast.error("Please approve marketplace first");
      return;
    }
    setSubmitting(true);

    try {
      // 1. 构造挂单结构
      const expiresAt = BigInt(Math.floor(Date.now() / 1000) + Number(days) * 86400);
      const salt = randomSalt();
      const message = {
        seller: address,
        nftContract: CONTRACTS.luluNft,
        tokenId: BigInt(tokenId),
        priceToken: CONTRACTS.luluCoin,
        priceAmount: parseUnits(price, 18),
        expiresAt,
        salt
      };

      // 2. 钱包签名 EIP-712 typed data
      toast.loading("Sign in wallet...", { id: "sign" });
      const signature = await signTypedDataAsync({
        domain: LISTING_DOMAIN,
        types: LISTING_TYPES,
        primaryType: "Listing",
        message
      });

      // 3. 提交后端
      toast.loading("Submitting to backend...", { id: "sign" });
      await api.post("/listings", {
        seller: message.seller,
        nftContract: message.nftContract,
        tokenId: message.tokenId.toString(),
        priceToken: message.priceToken,
        priceAmount: message.priceAmount.toString(),
        salt: message.salt,
        expiresAt: new Date(Number(expiresAt) * 1000).toISOString(),
        signature
      });

      toast.success("Listing created!", { id: "sign" });
    } catch (e: any) {
      toast.error(e?.response?.data?.error || e?.shortMessage || e?.message || "Failed", { id: "sign" });
    } finally {
      setSubmitting(false);
    }
  };

  if (!isConnected) {
    return <div className="text-center py-12 text-gray-500">Connect wallet to create a listing.</div>;
  }

  return (
    <div className="max-w-md mx-auto">
      <h1 className="text-3xl font-bold mb-6">List NFT for Sale</h1>

      <div className="space-y-4 border border-gray-200 dark:border-gray-800 rounded-2xl p-6 bg-white/50 dark:bg-black/20">
        {!isApproved && (
          <div className="p-3 bg-yellow-50 dark:bg-yellow-900/20 border border-yellow-200 dark:border-yellow-800 rounded-xl text-sm">
            <div className="font-medium text-yellow-800 dark:text-yellow-300">⚠️ Approval needed</div>
            <p className="text-yellow-700 dark:text-yellow-400 mt-1">
              Marketplace needs permission to transfer your NFTs.
            </p>
            <button
              onClick={handleApprove}
              className="mt-2 px-3 py-1.5 text-sm rounded-lg bg-yellow-600 hover:bg-yellow-700 text-white"
            >
              Approve once
            </button>
          </div>
        )}

        <div>
          <label className="block text-sm font-medium mb-2">Token ID</label>
          <input
            type="number"
            value={tokenId}
            onChange={e => setTokenId(e.target.value)}
            className="w-full px-3 py-2 rounded-xl border border-gray-300 dark:border-gray-700 bg-white dark:bg-black"
          />
        </div>

        <div>
          <label className="block text-sm font-medium mb-2">Price (LLC)</label>
          <input
            type="number"
            value={price}
            onChange={e => setPrice(e.target.value)}
            className="w-full px-3 py-2 rounded-xl border border-gray-300 dark:border-gray-700 bg-white dark:bg-black"
          />
        </div>

        <div>
          <label className="block text-sm font-medium mb-2">Expires In (days)</label>
          <input
            type="number"
            value={days}
            onChange={e => setDays(e.target.value)}
            className="w-full px-3 py-2 rounded-xl border border-gray-300 dark:border-gray-700 bg-white dark:bg-black"
          />
        </div>

        <button
          onClick={handleList}
          disabled={submitting || !isApproved}
          className="w-full px-4 py-3 rounded-xl bg-brand text-white font-medium hover:bg-brand-dark disabled:opacity-50 flex items-center justify-center gap-2"
        >
          {submitting && <Loader2 className="w-4 h-4 animate-spin" />}
          {submitting ? "Processing..." : "Sign & List"}
        </button>

        <p className="text-xs text-gray-500 text-center">
          Signing is free (off-chain). The actual sale happens when a buyer fills it.
        </p>
      </div>
    </div>
  );
}
