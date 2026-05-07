"use client";

import { useEffect, useState } from "react";
import { tokenStorage } from "./api";

/**
 * 响应式的 "当前是否已登录" 信号。
 *
 * 监听两个事件：
 *  - `auth-changed`：本标签页 login/logout 时由 auth.ts 派发
 *  - `storage`：其他标签页改 localStorage 时浏览器自动派发
 */
export function useHasJwt(): boolean {
  const [hasJwt, setHasJwt] = useState<boolean>(() =>
    typeof window !== "undefined" && !!tokenStorage.get()
  );

  useEffect(() => {
    const refresh = () => setHasJwt(!!tokenStorage.get());
    window.addEventListener("auth-changed", refresh);
    window.addEventListener("storage", refresh);
    return () => {
      window.removeEventListener("auth-changed", refresh);
      window.removeEventListener("storage", refresh);
    };
  }, []);

  return hasJwt;
}
