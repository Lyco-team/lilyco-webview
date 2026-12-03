import { Gamepad2, Play, Monitor, Library } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useState } from "react";

declare global {
  interface Window {
    ipc?: { postMessage(message: string): void };
  }
}
export function App() {
  const [status, setStatus] = useState("");
  function launch() {
    if (!window.ipc) { setStatus("当前环境未连接原生宿主"); return; }
    window.ipc.postMessage("launch-yuzu");
    setStatus("已请求启动 Yuzu，请查看游戏窗口");
  }
  return <main className="mx-auto max-w-5xl p-5 md:p-10">
    <header className="flex items-center gap-3 border-b pb-5">
      <Library size={28}/><div><h1 className="text-2xl font-semibold">Lilyco WebView</h1><p className="text-sm text-muted-foreground">应用中心</p></div>
    </header>
    <section className="mt-8">
      <h2 className="mb-4 text-lg font-semibold">游戏引擎</h2>
      <article className="max-w-md rounded-xl border bg-card p-5">
        <div className="flex items-center gap-4"><Gamepad2 size={36}/><div><h3 className="font-semibold">Yuzu Engine</h3><p className="text-sm text-muted-foreground">本地 WebView 游戏运行器</p></div></div>
        <p className="my-5 text-sm text-muted-foreground">需要本机 Yuzu 服务运行于 127.0.0.1:4302。</p>
        <Button onClick={launch}><Play size={16}/>启动</Button>
        <p role="status" className="mt-3 text-sm">{status}</p>
      </article>
    </section>
    <footer className="mt-10 flex gap-2 text-sm text-muted-foreground"><Monitor size={16}/>共享管理界面 · 原生宿主</footer>
  </main>;
}
