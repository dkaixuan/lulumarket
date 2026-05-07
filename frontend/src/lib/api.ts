import axios, { AxiosError, AxiosRequestConfig } from "axios";

const baseURL = process.env.NEXT_PUBLIC_BACKEND_URL || "http://localhost:8080";

export const api = axios.create({
  baseURL: `${baseURL}/api`,
  timeout: 15000
});

const TOKEN_KEY = "lulumarket-jwt";
const REFRESH_KEY = "lulumarket-refresh";

export const tokenStorage = {
  get: () => (typeof window !== "undefined" ? localStorage.getItem(TOKEN_KEY) : null),
  set: (token: string) => {
    if (typeof window !== "undefined") localStorage.setItem(TOKEN_KEY, token);
  },
  getRefresh: () => (typeof window !== "undefined" ? localStorage.getItem(REFRESH_KEY) : null),
  setRefresh: (token: string) => {
    if (typeof window !== "undefined") localStorage.setItem(REFRESH_KEY, token);
  },
  clear: () => {
    if (typeof window !== "undefined") {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(REFRESH_KEY);
    }
  }
};

api.interceptors.request.use(config => {
  const token = tokenStorage.get();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let refreshing: Promise<string | null> | null = null;

async function performRefresh(): Promise<string | null> {
  const refreshToken = tokenStorage.getRefresh();
  if (!refreshToken) return null;
  try {
    const { data } = await axios.post<{ token: string; refreshToken: string }>(
      `${baseURL}/api/auth/refresh`,
      { refreshToken },
      { timeout: 15000 }
    );
    tokenStorage.set(data.token);
    tokenStorage.setRefresh(data.refreshToken);
    return data.token;
  } catch {
    tokenStorage.clear();
    return null;
  }
}

api.interceptors.response.use(
  res => res,
  async (err: AxiosError) => {
    const original = err.config as (AxiosRequestConfig & { _retry?: boolean }) | undefined;
    if (err.response?.status === 401 && original && !original._retry && tokenStorage.getRefresh()) {
      original._retry = true;
      if (!refreshing) refreshing = performRefresh().finally(() => { refreshing = null; });
      const newToken = await refreshing;
      if (newToken) {
        original.headers = { ...(original.headers ?? {}), Authorization: `Bearer ${newToken}` };
        return api.request(original);
      }
    }
    if (err.response?.status === 401) tokenStorage.clear();
    return Promise.reject(err);
  }
);
