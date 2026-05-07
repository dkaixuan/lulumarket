"use client";

import { usePathname } from "next/navigation";
import { ConnectWallet } from "./connect-wallet";
import { PROJECTS } from "@/lib/projects";

/**
 * 顶部条：左侧显示当前所在项目，右侧钱包按钮。
 * 项目内部的子菜单（如 lulumarket 的 Browse/Mint/List/Profile）由该项目的 layout 渲染。
 */
export function TopBar() {
  const pathname = usePathname();
  const project = PROJECTS.find(p => pathname === p.href || pathname.startsWith(p.href + "/"));

  return (
    <header className="border-b border-gray-200 dark:border-gray-800 bg-white/70 dark:bg-black/70 backdrop-blur sticky top-0 z-30">
      <div className="px-6 h-14 flex items-center justify-between">
        <div className="text-sm text-gray-600 dark:text-gray-400">
          {project ? project.name : "Home"}
        </div>
        <ConnectWallet />
      </div>
    </header>
  );
}
