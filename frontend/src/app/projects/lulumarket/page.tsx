"use client";

import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { Listing, Page } from "@/types";
import { ListingCard } from "@/components/listing-card";

export default function HomePage() {
  const { data, isLoading, error } = useQuery({
    queryKey: ["listings", "active"],
    queryFn: async () => {
      const { data } = await api.get<Page<Listing>>("/listings", {
        params: { size: 24 }
      });
      return data;
    },
    refetchInterval: 10_000   // 每 10 秒刷新
  });

  return (
    <div>
      <div className="mb-8">
        <h1 className="text-3xl font-bold mb-2">Marketplace</h1>
        <p className="text-gray-600 dark:text-gray-400">
          Browse all active NFT listings. Buy with LuLuCoin.
        </p>
      </div>

      {isLoading && <div className="text-center py-12 text-gray-500">Loading...</div>}
      {error && (
        <div className="text-center py-12 text-red-500">
          Failed to load listings. Is the backend running on port 8080?
        </div>
      )}
      {data && data.content.length === 0 && (
        <div className="text-center py-12 text-gray-500">
          No active listings yet. Be the first to <a href="/projects/lulumarket/list" className="text-brand underline">list one</a>!
        </div>
      )}
      {data && data.content.length > 0 && (
        <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-4">
          {data.content.map(listing => (
            <ListingCard key={listing.id} listing={listing} />
          ))}
        </div>
      )}
    </div>
  );
}
