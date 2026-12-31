import { Redis } from "@upstash/redis";
import { env } from "./env.js";

const redis = env.UPSTASH_REDIS_REST_URL && env.UPSTASH_REDIS_REST_TOKEN
  ? new Redis({ url: env.UPSTASH_REDIS_REST_URL, token: env.UPSTASH_REDIS_REST_TOKEN })
  : null;

export async function cached<T>(key: string, ttlSeconds: number, loader: () => Promise<T>): Promise<T> {
  if (redis) {
    try {
      const hit = await redis.get<T>(key);
      if (hit !== null) return hit;
    } catch { /* Redis outage must not take down the API. */ }
  }
  const value = await loader();
  if (redis) {
    try { await redis.set(key, value, { ex: ttlSeconds }); } catch { /* Cache is optional. */ }
  }
  return value;
}
