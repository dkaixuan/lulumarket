"use client";

import { useAccount } from "wagmi";
import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { Nft, OrderRecord } from "@/types";
import { NftCard } from "@/components/nft-card";
import { useRouter } from "next/navigation";
import { shortAddress, formatTokenAmount } from "@/lib/utils";

export default function ProfilePage() {
  const { address, isConnected } = useAccount();
  const router = useRouter();

  const { data: nfts, isLoading: loadingNfts } = useQuery({
    queryKey: ["my-nfts", address],
    queryFn: async () => {
      const { data } = await api.get<Nft[]>(`/nfts/owner/${address}`);
      return data;
    },
    enabled: !!address
  });

  const { data: purchases, isLoading: loadingOrders } = useQuery({
    queryKey: ["my-orders", address],
    queryFn: async () => {
      const { data } = await api.get<OrderRecord[]>(`/orders/buyer/${address}`);
      return data;
    },
    enabled: !!address
  });

  if (!isConnected) {
    return <div className="text-center py-12 text-gray-500">Connect wallet to see your profile.</div>;
  }

  return (
    <div className="space-y-10">
      <div>
        <h1 className="text-3xl font-bold">My Profile</h1>
        <p className="text-gray-600 dark:text-gray-400 font-mono text-sm">{address}</p>
      </div>

      <section>
        <h2 className="text-xl font-semibold mb-4">My NFTs</h2>
        {loadingNfts && <div className="text-gray-500">Loading...</div>}
        {nfts && nfts.length === 0 && (
          <div className="text-gray-500">
            You don&apos;t own any NFTs yet. <a href="/projects/lulumarket/mint" className="text-brand underline">Mint one</a>.
          </div>
        )}
        {nfts && nfts.length > 0 && (
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-4">
            {nfts.map(nft => (
              <NftCard
                key={nft.id}
                nft={nft}
                onSell={() => router.push(`/projects/lulumarket/list?tokenId=${nft.tokenId}`)}
              />
            ))}
          </div>
        )}
      </section>

      <section>
        <h2 className="text-xl font-semibold mb-4">My Purchases</h2>
        {loadingOrders && <div className="text-gray-500">Loading...</div>}
        {purchases && purchases.length === 0 && (
          <div className="text-gray-500">No purchases yet.</div>
        )}
        {purchases && purchases.length > 0 && (
          <div className="border border-gray-200 dark:border-gray-800 rounded-2xl overflow-hidden">
            <table className="w-full text-sm">
              <thead className="bg-gray-50 dark:bg-gray-900">
                <tr>
                  <th className="text-left px-4 py-3 font-medium">Token ID</th>
                  <th className="text-left px-4 py-3 font-medium">Seller</th>
                  <th className="text-left px-4 py-3 font-medium">Price</th>
                  <th className="text-left px-4 py-3 font-medium">Tx</th>
                </tr>
              </thead>
              <tbody>
                {purchases.map(o => (
                  <tr key={o.id} className="border-t border-gray-200 dark:border-gray-800">
                    <td className="px-4 py-3">#{o.tokenId}</td>
                    <td className="px-4 py-3 font-mono">{shortAddress(o.seller)}</td>
                    <td className="px-4 py-3">{formatTokenAmount(o.priceAmount)} LLC</td>
                    <td className="px-4 py-3 font-mono text-xs">{shortAddress(o.txHash)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
