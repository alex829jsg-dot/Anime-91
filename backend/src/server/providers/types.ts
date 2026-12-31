export interface RemoteAnime {
  slug: string; title: string; alternateTitles: string[]; year: number | null;
  synopsis?: string; poster?: string | null; genres?: string[];
}
export interface RemoteEpisode { slug: string; number: number; title: string; duration?: number | null; thumbnail?: string | null }
export interface RemoteServer { id: string; url: string; audio: "sub" | "lat"; quality: string }
export interface ContentProvider {
  readonly key: string;
  search(query: string, signal: AbortSignal): Promise<RemoteAnime[]>;
  info(slug: string, signal: AbortSignal): Promise<RemoteAnime | null>;
  episodes(slug: string, signal: AbortSignal): Promise<RemoteEpisode[]>;
  servers(episodeSlug: string, signal: AbortSignal): Promise<RemoteServer[]>;
  resolve(serverId: string, signal: AbortSignal): Promise<string | null>;
}
