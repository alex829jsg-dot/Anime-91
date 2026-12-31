import { env } from "../env.js";
import { HttpContentProvider } from "./http-provider.js";
import type { ContentProvider } from "./types.js";

/*
 * Providers are adapters for a content API that you own or are licensed to use.
 * Do not add scraping adapters for third-party streaming websites here.
 * Add another adapter only when its upstream contract is authorized.
 */
export const providers: ContentProvider[] = env.PROVIDER_BASE_URL
  ? [new HttpContentProvider("primary", env.PROVIDER_BASE_URL)]
  : [];
