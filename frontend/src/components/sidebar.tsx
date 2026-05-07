"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { PROJECTS } from "@/lib/projects";
import { cn } from "@/lib/utils";

export function Sidebar() {
  const pathname = usePathname();

  return (
    <aside className="w-60 shrink-0 border-r border-gray-200 dark:border-gray-800 bg-white dark:bg-black sticky top-0 h-screen overflow-y-auto">
      <div className="px-5 py-5 border-b border-gray-200 dark:border-gray-800">
        <Link href="/" className="text-xl font-bold text-brand">
          LuLu Demo Hub
        </Link>
        <div className="text-[11px] text-gray-500 mt-1">Web3 教程项目集</div>
      </div>

      <nav className="px-3 py-4 space-y-1">
        <div className="px-2 pb-2 text-[11px] uppercase tracking-wider text-gray-500">
          Projects
        </div>
        {PROJECTS.map(p => {
          const active = pathname === p.href || pathname.startsWith(p.href + "/");
          return (
            <Link
              key={p.slug}
              href={p.href}
              className={cn(
                "block px-3 py-2 rounded-lg text-sm transition-colors",
                active
                  ? "bg-brand/10 text-brand font-medium"
                  : "text-gray-700 dark:text-gray-300 hover:bg-gray-100 dark:hover:bg-gray-900"
              )}
            >
              <div>{p.name}</div>
              <div className="text-[11px] text-gray-500 mt-0.5 line-clamp-2">{p.description}</div>
            </Link>
          );
        })}
      </nav>
    </aside>
  );
}
