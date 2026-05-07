import { api, tokenStorage } from "./api";

type TokenRes = { token: string; refreshToken: string; address: string; expiresAt: number };

/**
 * 通知所有组件"登录态变了"。useHasJwt 等 hook 会监听该事件触发重新计算。
 * 之所以走自定义事件而不是 React Context：避免把整棵树包在 Provider 里，
 * 也免去状态管理库依赖。代价是稍微"老派"，但够用。
 */
function dispatchAuthChanged() {
  if (typeof window !== "undefined") {
    window.dispatchEvent(new Event("auth-changed"));
  }
}

/**
 * SIWE (EIP-4361) login. Backend issues the full message — we just sign it as-is.
 */
export async function siweLogin(
  address: `0x${string}`,
  signMessageAsync: (args: { message: string }) => Promise<`0x${string}`>
): Promise<string> {
  const { data: nonceRes } = await api.get<{ nonce: string; message: string }>("/auth/nonce", {
    params: { address }
  });

  const signature = await signMessageAsync({ message: nonceRes.message });

  const { data } = await api.post<TokenRes>("/auth/verify", {
    address,
    nonce: nonceRes.nonce,
    signature
  });

  tokenStorage.set(data.token);
  tokenStorage.setRefresh(data.refreshToken);
  dispatchAuthChanged();
  return data.token;
}

export async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = tokenStorage.getRefresh();
  if (!refreshToken) return null;
  try {
    const { data } = await api.post<TokenRes>("/auth/refresh", { refreshToken });
    tokenStorage.set(data.token);
    tokenStorage.setRefresh(data.refreshToken);
    dispatchAuthChanged();
    return data.token;
  } catch {
    tokenStorage.clear();
    dispatchAuthChanged();
    return null;
  }
}

export async function logout() {
  const refreshToken = tokenStorage.getRefresh();
  try {
    await api.post("/auth/logout", refreshToken ? { refreshToken } : {});
  } catch {
    // best effort — backend may already consider us logged out
  }
  tokenStorage.clear();
  dispatchAuthChanged();
}

export function isLoggedIn(): boolean {
  return !!tokenStorage.get();
}
