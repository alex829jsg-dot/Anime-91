import { mediaAllowedOrigins } from "../env.js";
export function assertAllowedMediaUrl(raw: string): URL {
  const url = new URL(raw);
  if (url.protocol !== "https:" || !mediaAllowedOrigins.has(url.origin) || url.username || url.password) {
    throw new Error("media_url_not_allowed");
  }
  return url;
}
