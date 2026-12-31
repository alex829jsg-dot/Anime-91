import { z } from "zod";
import { env } from "../env.js";
import type { ContentProvider, RemoteAnime, RemoteEpisode, RemoteServer } from "./types.js";

const animeSchema = z.object({ slug: z.string(), title: z.string(), alternateTitles: z.array(z.string()).default([]), year: z.number().nullable().default(null), synopsis: z.string().optional(), poster: z.string().nullable().optional(), genres: z.array(z.string()).optional() });
const episodeSchema = z.object({ slug: z.string(), number: z.number(), title: z.string().default(""), duration: z.number().nullable().optional(), thumbnail: z.string().nullable().optional() });
const serverSchema = z.object({ id: z.string(), url: z.string().url(), audio: z.enum(["sub", "lat"]), quality: z.string() });

export class HttpContentProvider implements ContentProvider {
  constructor(public readonly key: string, private readonly baseUrl: string) {}
  private async get(path: string, signal: AbortSignal): Promise<unknown> {
    const url = new URL(path, this.baseUrl.endsWith("/") ? this.baseUrl : this.baseUrl + "/");
    const response = await fetch(url, {
      signal, headers: { "accept": "application/json", "user-agent": "KuriKuri/1.0 (+authorized-content-api)" },
      redirect: "error"
    });
    if (!response.ok) throw new Error("content_source_unavailable");
    return response.json();
  }
  async search(query: string, signal: AbortSignal): Promise<RemoteAnime[]> {
    const raw = await this.get("v1/search?q=" + encodeURIComponent(query), signal);
    return z.array(animeSchema).parse(raw).map(x => x as RemoteAnime);
  }
  async info(slug: string, signal: AbortSignal): Promise<RemoteAnime | null> {
    const raw = await this.get("v1/anime/" + encodeURIComponent(slug), signal);
    if (raw === null) return null;
    return animeSchema.parse(raw) as RemoteAnime;
  }
  async episodes(slug: string, signal: AbortSignal): Promise<RemoteEpisode[]> {
    const raw = await this.get("v1/anime/" + encodeURIComponent(slug) + "/episodes", signal);
    return z.array(episodeSchema).parse(raw) as RemoteEpisode[];
  }
  async servers(episodeSlug: string, signal: AbortSignal): Promise<RemoteServer[]> {
    const raw = await this.get("v1/episodes/" + encodeURIComponent(episodeSlug) + "/servers", signal);
    return z.array(serverSchema).parse(raw) as RemoteServer[];
  }
  async resolve(serverId: string, signal: AbortSignal): Promise<string | null> {
    const raw = await this.get("v1/servers/" + encodeURIComponent(serverId) + "/resolve", signal);
    const result = z.object({ url: z.string().url().nullable() }).parse(raw);
    return result.url;
  }
}
