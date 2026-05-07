"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { cn } from "@/lib/utils";

const tabs = [
  { href: "/projects/lulumarket", label: "Browse" },
  { href: "/projects/lulumarket/mint", label: "Mint NFT" },
  { href: "/projects/lulumarket/list", label: "List for Sale" },
  { href: "/projects/lulumarket/profile", label: "My Profile" }
];

export default function LulumarketLayout({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();

  return (
    <div className="max-w-6xl">
      <div className="border-b border-gray-200 dark:border-gray-800 mb-6">
        <div className="flex gap-6 overflow-x-auto">
          {tabs.map(t => {
            const active = pathname === t.href;
            return (
              <Link
                key={t.href}
                href={t.href}
                className={cn(
                  "py-3 text-sm font-medium border-b-2 transition-colors",
                  active
                    ? "border-brand text-brand"
                    : "border-transparent text-gray-600 dark:text-gray-400 hover:text-brand"
                )}
              >
                {t.label}
              </Link>
            );
          })}
        </div>
      </div>
      {children}
    </div>
  );
}
