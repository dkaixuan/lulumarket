"use client";

import { ConnectButton } from "@rainbow-me/rainbowkit";
import { useAccount, useSignMessage } from "wagmi";
import { useEffect, useState } from "react";
import { siweLogin, logout } from "@/lib/auth";
import { useHasJwt } from "@/lib/use-has-jwt";
import toast from "react-hot-toast";
import { LogIn, LogOut } from "lucide-react";

/**
 * 钱包连接 + SIWE 登录
 *
 * <p>RainbowKit 处理"连接钱包"，本组件再加一层"用钱包签名换 JWT"。
 * 登录态来自 useHasJwt（响应式），保证全站组件看到的状态一致。</p>
 */
export function ConnectWallet() {
  const { address, isConnected } = useAccount();
  const { signMessageAsync } = useSignMessage();
  const authed = useHasJwt();
  const [loading, setLoading] = useState(false);

  // 钱包断开时清除 JWT
  useEffect(() => {
    if (!isConnected && authed) {
      void logout();
    }
  }, [isConnected, authed]);

  const handleLogin = async () => {
    if (!address) return;
    setLoading(true);
    try {
      await siweLogin(address, signMessageAsync);
      // siweLogin 内部会派发 auth-changed 事件，useHasJwt 自动重算
      toast.success("Login successful");
    } catch (e: any) {
      toast.error(e?.response?.data?.error || e?.message || "Login failed");
    } finally {
      setLoading(false);
    }
  };

  const handleLogout = async () => {
    await logout();
    toast.success("Logged out");
  };

  return (
    <div className="flex items-center gap-2">
      <ConnectButton showBalance={false} accountStatus="address" chainStatus="icon" />
      {isConnected && !authed && (
        <button
          onClick={handleLogin}
          disabled={loading}
          className="flex items-center gap-1 px-3 py-2 text-sm font-medium rounded-xl bg-brand text-white hover:bg-brand-dark disabled:opacity-50"
        >
          <LogIn className="w-4 h-4" />
          {loading ? "Signing..." : "Sign In"}
        </button>
      )}
      {isConnected && authed && (
        <button
          onClick={handleLogout}
          className="flex items-center gap-1 px-3 py-2 text-sm font-medium rounded-xl border border-gray-300 dark:border-gray-700 hover:bg-gray-100 dark:hover:bg-gray-900"
        >
          <LogOut className="w-4 h-4" />
          Logout
        </button>
      )}
    </div>
  );
}
