import { providers } from "./providers.js";
import type { RemoteServer } from "./types.js";
import { env } from "../env.js";

const failures = new Map<string, { count: number; until: number }>();
function available(key: string): boolean {
  const item = failures.get(key);
  return !item || item.until <= Date.now();
}
function fail(key: string): void {
  const old = failures.get(key) ?? { count: 0, until: 0 };
  const count = old.count + 1;
  failures.set(key, { count, until: count >= 3 ? Date.now() + 60_000 : 0 });
}
function succeed(key: string): void { failures.delete(key); }

export async function fastestServers(episodeSlug: string): Promise<RemoteServer[]> {
  const active = providers.filter(p => available(p.key));
  if (!active.length) throw new Error("no_provider_available");
  const attempts = active.map(async provider => {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), env.PROVIDER_TIMEOUT_MS);
    try {
      const result = await provider.servers(episodeSlug, controller.signal);
      succeed(provider.key);
      return result;
    } catch (error) { fail(provider.key); throw error; }
    finally { clearTimeout(timer); }
  });
  const settled = await Promise.any(attempts);
  return settled;
}
