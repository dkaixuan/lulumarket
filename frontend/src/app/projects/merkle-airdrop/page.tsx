"use client";

import { useEffect } from "react";
import { useAccount, useReadContract, useWriteContract, useWaitForTransactionReceipt } from "wagmi";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { formatUnits } from "viem";
import toast from "react-hot-toast";
import {
  Coins,
  GitBranch,
  Hash,
  Wallet,
  Sparkles,
  History,
  Copy,
  CheckCircle2,
  XCircle,
  Loader2,
  Lock,
  Gift,
  ShieldCheck
} from "lucide-react";
import { CONTRACTS, airdropAbi, luluCoinAbi } from "@/lib/contracts";
import { api } from "@/lib/api";
import { shortAddress } from "@/lib/utils";

type AirdropInfo = {
  airdropContract: string;
  tokenContract: string;
  merkleRoot: string;
  onChainRoot: string | null;
  poolBalance: string;
  allowlistSize: number;
};

type AllocationResponse = {
  address: string;
  amount: string;
  proof: string[];
  claimed: boolean;
};

type ClaimItem = {
  id: number;
  account: string;
  amount: string;
  txHash: string;
  blockNumber: number;
  claimedAt: string | null;
};

export default function MerkleAirdropPage() {
  const { address, isConnected } = useAccount();
  const queryClient = useQueryClient();

  // 池信息
  const { data: info, isLoading: loadingInfo } = useQuery<AirdropInfo>({
    queryKey: ["airdrop-info"],
    queryFn: async () => (await api.get<AirdropInfo>("/merkle-airdrop/info")).data,
    refetchInterval: 5000
  });

  // 当前账户的分配（404 = 不在白名单，react-query 会把它当 error）
  const { data: allocation, error: allocationError, isLoading: loadingAlloc } = useQuery<AllocationResponse>({
    queryKey: ["airdrop-allocation", address],
    queryFn: async () =>
      (await api.get<AllocationResponse>(`/merkle-airdrop/allocation/${address}`)).data,
    enabled: !!address,
    refetchInterval: 5000,
    retry: false   // 404 别重试
  });

  // 历史 claim
  const { data: claims, isLoading: loadingClaims } = useQuery<ClaimItem[]>({
    queryKey: ["airdrop-claims"],
    queryFn: async () =>
      (await api.get<ClaimItem[]>("/merkle-airdrop/claims", { params: { size: 30 } })).data,
    refetchInterval: 5000
  });

  // 链上 ERC20 元数据（symbol/decimals）
  const tokenAddr = info?.tokenContract as `0x${string}` | undefined;
  const { data: symbol } = useReadContract({
    address: tokenAddr, abi: luluCoinAbi, functionName: "symbol",
    query: { enabled: !!tokenAddr && tokenAddr !== "0x0000000000000000000000000000000000000000" }
  });
  const { data: decimalsRaw } = useReadContract({
    address: tokenAddr, abi: luluCoinAbi, functionName: "decimals",
    query: { enabled: !!tokenAddr && tokenAddr !== "0x0000000000000000000000000000000000000000" }
  });
  const decimals = (decimalsRaw as number | undefined) ?? 18;
  const sym = (symbol as string | undefined) ?? "LLC";

  // claim 写交易
  const { writeContractAsync, data: txHash, isPending: txPending } = useWriteContract();
  const { isLoading: txMining, isSuccess: txMined } =
    useWaitForTransactionReceipt({ hash: txHash });

  useEffect(() => {
    if (txMined) {
      toast.success("Claim confirmed");
      queryClient.invalidateQueries({ queryKey: ["airdrop-info"] });
      queryClient.invalidateQueries({ queryKey: ["airdrop-allocation", address] });
      queryClient.invalidateQueries({ queryKey: ["airdrop-claims"] });
    }
  }, [txMined, queryClient, address]);

  const txBusy = txPending || txMining;

  async function handleClaim() {
    if (!info?.airdropContract || !address || !allocation) return;
    try {
      await writeContractAsync({
        address: info.airdropContract as `0x${string}`,
        abi: airdropAbi,
        functionName: "claim",
        args: [
          address,
          BigInt(allocation.amount),
          allocation.proof as `0x${string}`[]
        ]
      });
      toast.success("Claim tx submitted");
    } catch (e) {
      toast.error((e as Error).message.slice(0, 120));
    }
  }

  const rootMatch = info?.merkleRoot && info.onChainRoot
    && info.merkleRoot.toLowerCase() === info.onChainRoot.toLowerCase();

  const notInAllowlist =
    isConnected && !!allocationError && (allocationError as any)?.response?.status === 404;

  return (
    <div className="max-w-6xl space-y-8">
      {/* Hero */}
      <section className="relative overflow-hidden rounded-3xl border border-gray-200 dark:border-gray-800 bg-gradient-to-br from-fuchsia-50 via-white to-indigo-50 dark:from-fuchsia-950/30 dark:via-black dark:to-indigo-950/30 px-8 py-10">
        <div className="absolute -top-20 -right-20 w-64 h-64 bg-fuchsia-400/20 rounded-full blur-3xl" aria-hidden />
        <div className="absolute -bottom-20 -left-20 w-64 h-64 bg-indigo-400/20 rounded-full blur-3xl" aria-hidden />

        <div className="relative flex flex-col md:flex-row md:items-end md:justify-between gap-6">
          <div>
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-fuchsia-500/10 text-fuchsia-700 dark:text-fuchsia-400 text-xs font-medium mb-4">
              <Sparkles className="w-3.5 h-3.5" />
              Merkle Airdrop 教学项目
            </div>
            <h1 className="text-4xl md:text-5xl font-bold tracking-tight bg-gradient-to-r from-fuchsia-500 to-indigo-500 bg-clip-text text-transparent">
              LLC Airdrop
            </h1>
            <p className="mt-3 text-gray-600 dark:text-gray-400 max-w-xl">
              链下生成 Merkle 树，链上只存 root。用户提交 <code className="font-mono text-sm bg-gray-100 dark:bg-gray-800 px-1.5 py-0.5 rounded">(address, amount, proof)</code> 即可领币。
              "白名单巨大也不全量上链"的经典工程套路。
            </p>
          </div>

          <div className="grid grid-cols-2 gap-3 min-w-[280px]">
            <HeroStat
              icon={<Coins className="w-4 h-4" />}
              label="Pool"
              value={info ? formatUnits(BigInt(info.poolBalance), decimals) : "…"}
              suffix={sym}
              accent
            />
            <HeroStat
              icon={<ShieldCheck className="w-4 h-4" />}
              label="Allowlist"
              value={info ? String(info.allowlistSize) : "…"}
              suffix="addrs"
            />
          </div>
        </div>
      </section>

      {/* Meta strip */}
      <section className="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <MetaCard icon={<Hash className="w-4 h-4" />}     label="Airdrop"  value={info?.airdropContract ?? ""} empty="未部署" />
        <MetaCard icon={<Coins className="w-4 h-4" />}    label="Token"    value={info?.tokenContract  ?? ""} empty="未部署" />
        <RootCard root={info?.merkleRoot} onChain={info?.onChainRoot} match={rootMatch} loading={loadingInfo} />
      </section>

      {/* Claim panel */}
      <section className="rounded-3xl border border-gray-200 dark:border-gray-800 bg-white dark:bg-black overflow-hidden">
        <div className="px-6 py-5 border-b border-gray-200 dark:border-gray-800">
          <h2 className="text-lg font-semibold flex items-center gap-2">
            <Gift className="w-4 h-4 text-fuchsia-500" />
            Claim Your Airdrop
          </h2>
          <p className="text-sm text-gray-500 mt-0.5">连接钱包后看你能领多少</p>
        </div>

        <div className="p-6">
          {!isConnected && (
            <EmptyState
              icon={<Wallet className="w-5 h-5" />}
              title="还没连接钱包"
              hint="点击右上角 Connect Wallet 按钮"
            />
          )}

          {isConnected && loadingAlloc && (
            <div className="flex items-center gap-2 text-sm text-gray-500">
              <Loader2 className="w-4 h-4 animate-spin" /> 查询分配中…
            </div>
          )}

          {notInAllowlist && (
            <EmptyState
              icon={<Lock className="w-5 h-5" />}
              title="当前账户不在 allowlist 中"
              hint={`本 demo 的 allowlist 是 anvil 账户 #1/#2/#3，请用对应私钥连接钱包。
              账户 #1: 0x70997970C51812dc3A010C7d01b50e0d17dc79C8`}
            />
          )}

          {isConnected && allocation && (
            <div className="grid sm:grid-cols-3 gap-5 items-stretch">
              <div className="sm:col-span-2 rounded-2xl border border-fuchsia-200/60 dark:border-fuchsia-900/40 bg-fuchsia-50/30 dark:bg-fuchsia-950/10 p-5">
                <div className="text-xs uppercase tracking-wider text-gray-500 mb-2">Your Allocation</div>
                <div className="text-3xl font-bold mb-1 tabular-nums">
                  {formatUnits(BigInt(allocation.amount), decimals)}{" "}
                  <span className="text-lg text-gray-500 font-medium">{sym}</span>
                </div>
                <div className="text-xs text-gray-500 mb-3 font-mono">{allocation.address}</div>

                <div className="flex items-center gap-2 text-xs text-gray-500">
                  <GitBranch className="w-3.5 h-3.5" />
                  <span>Proof: {allocation.proof.length} 层</span>
                  <span className="text-gray-400">·</span>
                  <span>从根到叶子需要 {allocation.proof.length} 个 sibling hash</span>
                </div>
              </div>

              <div className="flex flex-col">
                {allocation.claimed ? (
                  <div className="rounded-2xl border border-emerald-200/60 dark:border-emerald-900/40 bg-emerald-50/30 dark:bg-emerald-950/10 p-5 flex flex-col items-center justify-center text-center flex-1">
                    <CheckCircle2 className="w-8 h-8 text-emerald-500 mb-2" />
                    <div className="text-sm font-semibold text-emerald-700 dark:text-emerald-400">Already Claimed</div>
                    <div className="text-xs text-gray-500 mt-1">这个地址已经领过了</div>
                  </div>
                ) : (
                  <button
                    onClick={handleClaim}
                    disabled={txBusy || !info?.airdropContract}
                    className="flex-1 rounded-2xl bg-gradient-to-br from-fuchsia-500 to-indigo-500 hover:from-fuchsia-600 hover:to-indigo-600 disabled:opacity-50 disabled:cursor-not-allowed text-white font-semibold flex flex-col items-center justify-center gap-1 transition-all"
                  >
                    {txBusy ? (
                      <>
                        <Loader2 className="w-6 h-6 animate-spin" />
                        <span className="text-sm">Pending…</span>
                      </>
                    ) : (
                      <>
                        <Gift className="w-6 h-6" />
                        <span>Claim</span>
                        <span className="text-xs font-normal opacity-80">submit proof on-chain</span>
                      </>
                    )}
                  </button>
                )}
              </div>
            </div>
          )}
        </div>
      </section>

      {/* History */}
      <section className="rounded-3xl border border-gray-200 dark:border-gray-800 bg-white dark:bg-black overflow-hidden">
        <div className="px-6 py-5 border-b border-gray-200 dark:border-gray-800 flex items-center justify-between">
          <div>
            <h2 className="text-lg font-semibold flex items-center gap-2">
              <History className="w-4 h-4 text-fuchsia-500" />
              Claim History
            </h2>
            <p className="text-sm text-gray-500 mt-0.5">由后端 indexer 实时扫块入库</p>
          </div>
          {claims && claims.length > 0 && (
            <span className="text-xs text-gray-500">
              共 <span className="font-semibold text-gray-700 dark:text-gray-300">{claims.length}</span> 条
            </span>
          )}
        </div>

        {loadingClaims ? (
          <div className="p-6 flex items-center gap-2 text-sm text-gray-500">
            <Loader2 className="w-4 h-4 animate-spin" />
            正在加载…
          </div>
        ) : !claims || claims.length === 0 ? (
          <div className="p-6">
            <EmptyState
              icon={<History className="w-5 h-5" />}
              title="还没有人领过"
              hint="第一笔 claim 上链后大约 5 秒会出现在这里（safe-depth + scan interval）"
            />
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="text-left text-[11px] uppercase tracking-wider text-gray-500 bg-gray-50 dark:bg-gray-900/50">
                  <th className="px-6 py-3 font-medium">Account</th>
                  <th className="px-3 py-3 font-medium text-right">Amount</th>
                  <th className="px-3 py-3 font-medium">Block</th>
                  <th className="px-6 py-3 font-medium">Tx</th>
                </tr>
              </thead>
              <tbody>
                {claims.map(c => (
                  <tr key={c.id} className="border-t border-gray-100 dark:border-gray-900 hover:bg-gray-50/50 dark:hover:bg-gray-900/30 transition-colors">
                    <td className="px-6 py-3"><AddressCell value={c.account} /></td>
                    <td className="px-3 py-3 text-right font-medium tabular-nums">
                      {formatUnits(BigInt(c.amount), decimals)}{" "}
                      <span className="text-gray-500 font-normal">{sym}</span>
                    </td>
                    <td className="px-3 py-3 text-gray-500 tabular-nums">{c.blockNumber}</td>
                    <td className="px-6 py-3"><AddressCell value={c.txHash} mono /></td>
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

/* ---------------- subcomponents ---------------- */

function HeroStat({ icon, label, value, suffix, accent }: {
  icon: React.ReactNode; label: string; value: string; suffix?: string; accent?: boolean;
}) {
  return (
    <div className={`rounded-2xl px-4 py-3 border ${
      accent
        ? "bg-white dark:bg-black border-fuchsia-300/40 shadow-sm"
        : "bg-white/60 dark:bg-black/60 border-gray-200 dark:border-gray-800"
    }`}>
      <div className="flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-gray-500">
        {icon}{label}
      </div>
      <div className="mt-1 text-xl font-bold tabular-nums truncate">
        {value}
        {suffix && <span className="text-sm text-gray-500 font-medium ml-1">{suffix}</span>}
      </div>
    </div>
  );
}

function MetaCard({ icon, label, value, empty }: {
  icon: React.ReactNode; label: string; value: string; empty?: string;
}) {
  const display = value && value !== "0x0000000000000000000000000000000000000000"
    ? shortAddress(value)
    : empty || "—";
  const copyable = value && value.startsWith("0x") && value !== "0x0000000000000000000000000000000000000000";

  return (
    <div className="rounded-2xl border border-gray-200 dark:border-gray-800 bg-white dark:bg-black px-4 py-3">
      <div className="flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-gray-500">
        {icon}{label}
      </div>
      <div className="mt-1 flex items-center justify-between gap-2">
        <div className="font-mono text-sm truncate">{display}</div>
        {copyable && (
          <button
            onClick={() => { navigator.clipboard.writeText(value); toast.success("Copied"); }}
            className="text-gray-400 hover:text-fuchsia-500 transition-colors"
          >
            <Copy className="w-3.5 h-3.5" />
          </button>
        )}
      </div>
    </div>
  );
}

function RootCard({ root, onChain, match, loading }: {
  root?: string; onChain?: string | null; match?: boolean | "" | null; loading: boolean;
}) {
  return (
    <div className="rounded-2xl border border-gray-200 dark:border-gray-800 bg-white dark:bg-black px-4 py-3">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-gray-500">
          <GitBranch className="w-4 h-4" />Merkle Root
        </div>
        {!loading && root && onChain && (
          match
            ? <span className="inline-flex items-center gap-1 text-[10px] font-semibold px-1.5 py-0.5 rounded bg-emerald-100 text-emerald-700 dark:bg-emerald-900/30 dark:text-emerald-400">
                <CheckCircle2 className="w-3 h-3" /> match
              </span>
            : <span className="inline-flex items-center gap-1 text-[10px] font-semibold px-1.5 py-0.5 rounded bg-red-100 text-red-700 dark:bg-red-900/30 dark:text-red-400">
                <XCircle className="w-3 h-3" /> mismatch
              </span>
        )}
      </div>
      <div className="mt-1 font-mono text-xs text-gray-700 dark:text-gray-300 truncate" title={root || ""}>
        {root ? `${root.slice(0, 16)}…${root.slice(-10)}` : (loading ? "…" : "—")}
      </div>
      {!loading && root && !onChain && (
        <div className="text-[10px] text-amber-600 dark:text-amber-400 mt-0.5">
          合约还没部署 / 地址错
        </div>
      )}
    </div>
  );
}

function AddressCell({ value, mono }: { value: string; mono?: boolean }) {
  return (
    <button
      onClick={() => { navigator.clipboard.writeText(value); toast.success("Copied"); }}
      className={`group inline-flex items-center gap-1 text-gray-700 dark:text-gray-300 hover:text-fuchsia-500 transition-colors ${
        mono ? "font-mono text-xs" : "font-mono"
      }`}
      title={value}
    >
      {shortAddress(value)}
      <Copy className="w-3 h-3 opacity-0 group-hover:opacity-100 transition-opacity" />
    </button>
  );
}

function EmptyState({ icon, title, hint }: {
  icon: React.ReactNode; title: string; hint?: string;
}) {
  return (
    <div className="flex flex-col items-center justify-center py-10 text-center">
      <div className="w-12 h-12 rounded-full bg-gray-100 dark:bg-gray-900 flex items-center justify-center text-gray-400 mb-3">
        {icon}
      </div>
      <div className="text-sm font-medium text-gray-700 dark:text-gray-300">{title}</div>
      {hint && <div className="text-xs text-gray-500 mt-1 max-w-md whitespace-pre-line">{hint}</div>}
    </div>
  );
}
