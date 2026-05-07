import Link from "next/link";
import { PROJECTS } from "@/lib/projects";

export default function HomePage() {
  return (
    <div className="max-w-4xl">
      <div className="mb-8">
        <h1 className="text-3xl font-bold mb-2">LuLu Demo Hub</h1>
        <p className="text-gray-600 dark:text-gray-400">
          一组从零跑通的 Web3 教学项目。从左侧选择一个进入。
        </p>
      </div>

      <div className="grid sm:grid-cols-2 gap-4">
        {PROJECTS.map(p => (
          <Link
            key={p.slug}
            href={p.href}
            className="block border border-gray-200 dark:border-gray-800 rounded-2xl bg-white dark:bg-black p-5 hover:border-brand transition-colors"
          >
            <div className="text-lg font-semibold mb-1">{p.name}</div>
            <div className="text-sm text-gray-600 dark:text-gray-400">{p.description}</div>
          </Link>
        ))}
      </div>
    </div>
  );
}
