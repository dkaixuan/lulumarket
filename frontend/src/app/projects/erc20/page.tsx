"use client";

import { useEffect, useMemo, useState } from "react";
import { useAccount, useReadContract, useWriteContract, useWaitForTransactionReceipt } from "wagmi";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { formatUnits, parseUnits } from "viem";
import toast from "react-hot-toast";
import {
  Coins,
  Hash,
  User,
  Wallet,
  Flame,
  Sparkles,
  History,
  Copy,
  ArrowDownToLine,
  ArrowUpFromLine,
  ArrowRightLeft,
  Loader2,
  CheckCircle2,
  Lock
} from "lucide-react";
import { CONTRACTS, luluCoinAbi } from "@/lib/contracts";
import { api } from "@/lib/api";
import { useHasJwt } from "@/lib/use-has-jwt";
import { shortAddress } from "@/lib/utils";

type TokenInfo = {
  contract: string;
  name: string;
  symbol: string;
  decimals: number;
  totalSupply: string;
  owner: string;
};

type EventItem = {
  id: number;
  type: "MINT" | "BURN" | "TRANSFER";
  fromAddress: string;
  toAddress: string;
  amount: string;
  txHash: string;
  blockNumber: number;
  blockTime: string | null;
};

export default function Erc20Page() {
  const { address, isConnected } = useAccount();
  const queryClient = useQueryClient();
  const contract = CONTRACTS.erc20Coin;

  const { data: info, isLoading: loadingInfo } = useQuery<TokenInfo>({
    queryKey: ["erc20-info"],
    queryFn: async () => (await api.get<TokenInfo>("/erc20/info")).data,
    refetchInterval: 5000
  });

  const { data: balance, refetch: refetchBalance } = useReadContract({
    address: contract,
    abi: luluCoinAbi,
    functionName: "balanceOf",
    args: address ? [address] : undefined,
    query: { enabled: !!address && !!contract }
  });

  const hasJwt = useHasJwt();
  const { data: events, isLoading: loadingEvents } = useQuery<EventItem[]>({
    queryKey: ["erc20-events", "all"],
    queryFn: async () =>
      (await api.get<EventItem[]>("/erc20/events", { params: { size: 30 } })).data,
    enabled: hasJwt,
    refetchInterval: 5000
  });

  const isOwner =
    !!address && !!info?.owner && address.toLowerCase() === info.owner.toLowerCase();
  const decimals = info?.decimals ?? 18;
  const symbol = info?.symbol ?? "";

  const { writeContractAsync, data: txHash, isPending: txPending } = useWriteContract();
  const { isLoading: txMining, isSuccess: txMined } = useWaitForTransactionReceipt({
    hash: txHash
  });

  useEffect(() => {
    if (txMined) {
      toast.success("Transaction confirmed");
      refetchBalance();
      queryClient.invalidateQueries({ queryKey: ["erc20-info"] });
      queryClient.invalidateQueries({ queryKey: ["erc20-events", "all"] });
    }
  }, [txMined, refetchBalance, queryClient]);

  const [mintAmount, setMintAmount] = useState("100");
  const [burnAmount, setBurnAmount] = useState("10");

  const txBusy = txPending || txMining;

  async function handleMint() {
    if (!isConnected || !contract) return;
    try {
      await writeContractAsync({
        address: contract,
        abi: luluCoinAbi,
        functionName: "mint",
        args: [parseUnits(mintAmount, decimals)]
      });
      toast.success("Mint tx submitted");
    } catch (e) {
      toast.error((e as Error).message.slice(0, 120));
    }
  }

  async function handleBurn() {
    if (!isConnected || !contract) return;
    try {
      await writeContractAsync({
        address: contract,
        abi: luluCoinAbi,
        functionName: "burn",
        args: [parseUnits(burnAmount, decimals)]
      });
      toast.success("Burn tx submitted");
    } catch (e) {
      toast.error((e as Error).message.slice(0, 120));
    }
  }

  const totalSupplyDisplay = useMemo(() => {
    if (!info) return null;
    return formatUnits(BigInt(info.totalSupply), decimals);
  }, [info, decimals]);

  const balanceDisplay = useMemo(() => {
    if (balance == null) return null;
    return formatUnits(balance as bigint, decimals);
  }, [balance, decimals]);

  return (
    <div className="max-w-6xl space-y-8">
      {/* Hero */}
      <section className="relative overflow-hidden rounded-3xl border border-gray-200 dark:border-gray-800 bg-gradient-to-br from-indigo-50 via-white to-violet-50 dark:from-indigo-950/30 dark:via-black dark:to-violet-950/30 px-8 py-10">
        <div className="absolute -top-20 -right-20 w-64 h-64 bg-brand/20 rounded-full blur-3xl" aria-hidden />
        <div className="absolute -bottom-20 -left-20 w-64 h-64 bg-violet-400/20 rounded-full blur-3xl" aria-hidden />

        <div className="relative flex flex-col md:flex-row md:items-end md:justify-between gap-6">
          <div>
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-brand/10 text-brand text-xs font-medium mb-4">
              <Sparkles className="w-3.5 h-3.5" />
              ERC20 教学项目
            </div>
            <h1 className="text-4xl md:text-5xl font-bold tracking-tight bg-gradient-to-r from-brand to-violet-500 bg-clip-text text-transparent">
              {info?.name ?? "LuLuCoin"}
              <span className="text-gray-400 dark:text-gray-600 ml-3 text-2xl font-mono">
                {symbol ? `(${symbol})` : ""}
              </span>
            </h1>
            <p className="mt-3 text-gray-600 dark:text-gray-400 max-w-xl">
              一个最小可用的 <code className="font-mono text-sm bg-gray-100 dark:bg-gray-800 px-1.5 py-0.5 rounded">onlyOwner</code> ERC20，
              用来跑通"部署 → 铸造 → 链下索引 → 前端回显"全链路。
            </p>
          </div>

          <div className="grid grid-cols-2 gap-3 min-w-[280px]">
            <HeroStat
              icon={<Coins className="w-4 h-4" />}
              label="Total Supply"
              value={loadingInfo ? "…" : totalSupplyDisplay ? `${totalSupplyDisplay}` : "-"}
              suffix={symbol}
              accent
            />
            <HeroStat
              icon={<Wallet className="w-4 h-4" />}
              label="My Balance"
              value={
                !isConnected
                  ? "—"
                  : balanceDisplay != null
                    ? balanceDisplay
                    : "…"
              }
              suffix={isConnected ? symbol : "Connect"}
            />
          </div>
        </div>
      </section>

      {/* Token meta strip */}
      <section className="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <MetaCard
          icon={<Hash className="w-4 h-4" />}
          label="Contract"
          value={info?.contract ?? contract ?? ""}
          empty="未配置"
        />
        <MetaCard
          icon={<User className="w-4 h-4" />}
          label="Owner"
          value={info?.owner ?? ""}
          empty="—"
          highlight={isOwner}
          highlightLabel="That's you"
        />
        <MetaCard
          icon={<Coins className="w-4 h-4" />}
          label="Decimals"
          value={String(decimals)}
          mono={false}
        />
      </section>

      {/* Owner actions */}
      <section className="rounded-3xl border border-gray-200 dark:border-gray-800 bg-white dark:bg-black overflow-hidden">
        <div className="px-6 py-5 border-b border-gray-200 dark:border-gray-800 flex items-center justify-between">
          <div>
            <h2 className="text-lg font-semibold flex items-center gap-2">
              <Lock className="w-4 h-4 text-brand" />
              Owner Actions
            </h2>
            <p className="text-sm text-gray-500 mt-0.5">仅合约 owner 可以铸造或销毁</p>
          </div>
          {isConnected && (
            <span
              className={`text-xs font-medium px-2.5 py-1 rounded-full ${
                isOwner
                  ? "bg-emerald-100 text-emerald-700 dark:bg-emerald-900/30 dark:text-emerald-400"
                  : "bg-gray-100 text-gray-600 dark:bg-gray-800 dark:text-gray-400"
              }`}
            >
              {isOwner ? "OWNER" : "READ-ONLY"}
            </span>
          )}
        </div>

        <div className="p-6">
          {!isConnected && (
            <EmptyState
              icon={<Wallet className="w-5 h-5" />}
              title="还没连接钱包"
              hint="点击右上角的 Connect Wallet 按钮"
            />
          )}
          {isConnected && !isOwner && (
            <EmptyState
              icon={<Lock className="w-5 h-5" />}
              title="当前账户不是合约 owner"
              hint="切换到部署时使用的钱包（anvil 默认账户 #0：0xf39F…2266）"
            />
          )}
          {isConnected && isOwner && (
            <div className="grid sm:grid-cols-2 gap-5">
              <ActionCard
                tone="mint"
                icon={<ArrowDownToLine className="w-4 h-4" />}
                title="Mint"
                hint={`提交后 totalSupply 与 owner 余额各 +${mintAmount || 0} ${symbol}`}
                value={mintAmount}
                setValue={setMintAmount}
                buttonLabel="Mint"
                disabled={txBusy || !mintAmount}
                busy={txBusy}
                onSubmit={handleMint}
              />
              <ActionCard
                tone="burn"
                icon={<Flame className="w-4 h-4" />}
                title="Burn"
                hint={`销毁 owner 持有的 ${burnAmount || 0} ${symbol}`}
                value={burnAmount}
                setValue={setBurnAmount}
                buttonLabel="Burn"
                disabled={txBusy || !burnAmount}
                busy={txBusy}
                onSubmit={handleBurn}
              />
            </div>
          )}
        </div>
      </section>

      {/* Event history */}
      <section className="rounded-3xl border border-gray-200 dark:border-gray-800 bg-white dark:bg-black overflow-hidden">
        <div className="px-6 py-5 border-b border-gray-200 dark:border-gray-800 flex items-center justify-between">
          <div>
            <h2 className="text-lg font-semibold flex items-center gap-2">
              <History className="w-4 h-4 text-brand" />
              Event History
            </h2>
            <p className="text-sm text-gray-500 mt-0.5">由后端 indexer 实时扫块入库</p>
          </div>
          {hasJwt && events && events.length > 0 && (
            <span className="text-xs text-gray-500">
              共 <span className="font-semibold text-gray-700 dark:text-gray-300">{events.length}</span> 条
            </span>
          )}
        </div>

        {!hasJwt && (
          <div className="p-6">
            <EmptyState
              icon={<Lock className="w-5 h-5" />}
              title="需要登录后查看"
              hint="顶栏点击钱包按钮 → Sign-In with Ethereum"
            />
          </div>
        )}
        {hasJwt && loadingEvents && (
          <div className="p-6 flex items-center gap-2 text-sm text-gray-500">
            <Loader2 className="w-4 h-4 animate-spin" />
            正在加载事件…
          </div>
        )}
        {hasJwt && events && events.length === 0 && (
          <div className="p-6">
            <EmptyState
              icon={<History className="w-5 h-5" />}
              title="还没有索引到事件"
              hint="先 Mint 一笔，等几秒让 indexer 扫到（区块需 +safeDepth 确认）"
            />
          </div>
        )}
        {hasJwt && events && events.length > 0 && (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="text-left text-[11px] uppercase tracking-wider text-gray-500 bg-gray-50 dark:bg-gray-900/50">
                  <th className="px-6 py-3 font-medium">Type</th>
                  <th className="px-3 py-3 font-medium">From</th>
                  <th className="px-3 py-3 font-medium">To</th>
                  <th className="px-3 py-3 font-medium text-right">Amount</th>
                  <th className="px-3 py-3 font-medium">Block</th>
                  <th className="px-6 py-3 font-medium">Tx</th>
                </tr>
              </thead>
              <tbody>
                {events.map(e => (
                  <tr
                    key={e.id}
                    className="border-t border-gray-100 dark:border-gray-900 hover:bg-gray-50/50 dark:hover:bg-gray-900/30 transition-colors"
                  >
                    <td className="px-6 py-3">
                      <TypeBadge type={e.type} />
                    </td>
                    <td className="px-3 py-3">
                      <AddressCell value={e.fromAddress} />
                    </td>
                    <td className="px-3 py-3">
                      <AddressCell value={e.toAddress} />
                    </td>
                    <td className="px-3 py-3 text-right font-medium tabular-nums">
                      {formatUnits(BigInt(e.amount), decimals)}{" "}
                      <span className="text-gray-500 font-normal">{symbol}</span>
                    </td>
                    <td className="px-3 py-3 text-gray-500 tabular-nums">{e.blockNumber}</td>
                    <td className="px-6 py-3">
                      <AddressCell value={e.txHash} mono />
                    </td>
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

function HeroStat({
  icon,
  label,
  value,
  suffix,
  accent
}: {
  icon: React.ReactNode;
  label: string;
  value: string | null;
  suffix?: string;
  accent?: boolean;
}) {
  return (
    <div
      className={`rounded-2xl px-4 py-3 border ${
        accent
          ? "bg-white dark:bg-black border-brand/30 shadow-sm"
          : "bg-white/60 dark:bg-black/60 border-gray-200 dark:border-gray-800"
      }`}
    >
      <div className="flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-gray-500">
        {icon}
        {label}
      </div>
      <div className="mt-1 text-xl font-bold tabular-nums truncate">
        {value ?? "—"}
        {suffix && <span className="text-sm text-gray-500 font-medium ml-1">{suffix}</span>}
      </div>
    </div>
  );
}

function MetaCard({
  icon,
  label,
  value,
  empty,
  mono = true,
  highlight,
  highlightLabel
}: {
  icon: React.ReactNode;
  label: string;
  value: string;
  empty?: string;
  mono?: boolean;
  highlight?: boolean;
  highlightLabel?: string;
}) {
  const display = value || empty || "—";
  const truncated = mono && value.startsWith("0x") ? shortAddress(value) : display;

  return (
    <div className="rounded-2xl border border-gray-200 dark:border-gray-800 bg-white dark:bg-black px-4 py-3">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-1.5 text-[11px] uppercase tracking-wider text-gray-500">
          {icon}
          {label}
        </div>
        {highlight && highlightLabel && (
          <span className="text-[10px] font-semibold px-1.5 py-0.5 rounded bg-emerald-100 text-emerald-700 dark:bg-emerald-900/30 dark:text-emerald-400">
            {highlightLabel}
          </span>
        )}
      </div>
      <div className="mt-1 flex items-center justify-between gap-2">
        <div className={`${mono ? "font-mono text-sm" : "text-base font-semibold"} truncate`}>
          {truncated}
        </div>
        {value && value.startsWith("0x") && (
          <button
            onClick={() => {
              navigator.clipboard.writeText(value);
              toast.success("Copied");
            }}
            className="text-gray-400 hover:text-brand transition-colors"
            title="Copy"
          >
            <Copy className="w-3.5 h-3.5" />
          </button>
        )}
      </div>
    </div>
  );
}

function ActionCard({
  tone,
  icon,
  title,
  hint,
  value,
  setValue,
  buttonLabel,
  disabled,
  busy,
  onSubmit
}: {
  tone: "mint" | "burn";
  icon: React.ReactNode;
  title: string;
  hint: string;
  value: string;
  setValue: (v: string) => void;
  buttonLabel: string;
  disabled: boolean;
  busy: boolean;
  onSubmit: () => void;
}) {
  const isBurn = tone === "burn";
  return (
    <div
      className={`rounded-2xl border p-5 transition-colors ${
        isBurn
          ? "border-red-200/60 bg-red-50/30 dark:border-red-900/40 dark:bg-red-950/10"
          : "border-emerald-200/60 bg-emerald-50/30 dark:border-emerald-900/40 dark:bg-emerald-950/10"
      }`}
    >
      <div className={`flex items-center gap-2 text-sm font-semibold mb-3 ${
        isBurn ? "text-red-700 dark:text-red-400" : "text-emerald-700 dark:text-emerald-400"
      }`}>
        {icon}
        {title}
      </div>

      <div className="flex gap-2">
        <input
          type="text"
          inputMode="decimal"
          className="flex-1 border border-gray-300 dark:border-gray-700 rounded-lg px-3 py-2 bg-white dark:bg-black text-sm focus:outline-none focus:ring-2 focus:ring-brand/30 focus:border-brand"
          value={value}
          onChange={e => setValue(e.target.value)}
          placeholder="0.0"
        />
        <button
          className={`px-4 py-2 rounded-lg text-white text-sm font-medium inline-flex items-center gap-1.5 transition-all disabled:opacity-50 disabled:cursor-not-allowed ${
            isBurn
              ? "bg-red-600 hover:bg-red-700"
              : "bg-brand hover:bg-brand-dark"
          }`}
          onClick={onSubmit}
          disabled={disabled}
        >
          {busy ? (
            <>
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
              Pending
            </>
          ) : (
            <>
              <CheckCircle2 className="w-3.5 h-3.5" />
              {buttonLabel}
            </>
          )}
        </button>
      </div>
      <p className="text-xs text-gray-500 mt-2">{hint}</p>
    </div>
  );
}

function TypeBadge({ type }: { type: EventItem["type"] }) {
  const map = {
    MINT: {
      cls: "bg-emerald-100 text-emerald-700 dark:bg-emerald-900/30 dark:text-emerald-400 ring-emerald-200/60 dark:ring-emerald-900/60",
      icon: <ArrowDownToLine className="w-3 h-3" />
    },
    BURN: {
      cls: "bg-red-100 text-red-700 dark:bg-red-900/30 dark:text-red-400 ring-red-200/60 dark:ring-red-900/60",
      icon: <ArrowUpFromLine className="w-3 h-3" />
    },
    TRANSFER: {
      cls: "bg-gray-100 text-gray-700 dark:bg-gray-800 dark:text-gray-300 ring-gray-200/60 dark:ring-gray-700",
      icon: <ArrowRightLeft className="w-3 h-3" />
    }
  } as const;
  const s = map[type];
  return (
    <span
      className={`inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-semibold ring-1 ${s.cls}`}
    >
      {s.icon}
      {type}
    </span>
  );
}

function AddressCell({ value, mono }: { value: string; mono?: boolean }) {
  return (
    <button
      onClick={() => {
        navigator.clipboard.writeText(value);
        toast.success("Copied");
      }}
      className={`group inline-flex items-center gap-1 text-gray-700 dark:text-gray-300 hover:text-brand transition-colors ${
        mono ? "font-mono text-xs" : "font-mono"
      }`}
      title={value}
    >
      {shortAddress(value)}
      <Copy className="w-3 h-3 opacity-0 group-hover:opacity-100 transition-opacity" />
    </button>
  );
}

function EmptyState({
  icon,
  title,
  hint
}: {
  icon: React.ReactNode;
  title: string;
  hint?: string;
}) {
  return (
    <div className="flex flex-col items-center justify-center py-10 text-center">
      <div className="w-12 h-12 rounded-full bg-gray-100 dark:bg-gray-900 flex items-center justify-center text-gray-400 mb-3">
        {icon}
      </div>
      <div className="text-sm font-medium text-gray-700 dark:text-gray-300">{title}</div>
      {hint && <div className="text-xs text-gray-500 mt-1 max-w-sm">{hint}</div>}
    </div>
  );
}
