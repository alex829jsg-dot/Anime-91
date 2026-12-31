const endpoint = "https://graphql.anilist.co";
export interface MetadataAnime {
  id: string; title: string; originalTitle: string | null; synopsis: string;
  poster: string | null; backdrop: string | null; year: number | null;
  genres: string[]; status: string; score: number | null;
}
export async function searchAniList(query: string): Promise<MetadataAnime[]> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 5000);
  try {
    const response = await fetch(endpoint, {
      method: "POST", signal: controller.signal,
      headers: { "content-type": "application/json", "accept": "application/json" },
      body: JSON.stringify({ query: `query ($search: String) { Page(perPage: 10) { media(search: $search, type: ANIME) { id title { romaji english native } description(asHtml: false) coverImage { extraLarge large } bannerImage seasonYear genres status averageScore } } }`, variables: { search: query } })
    });
    if (!response.ok) return [];
    const body = await response.json() as { data?: { Page?: { media?: Array<Record<string, unknown>> } } };
    return (body.data?.Page?.media ?? []).map((m): MetadataAnime => {
      const title = m.title as { romaji?: string; english?: string; native?: string };
      const cover = m.coverImage as { extraLarge?: string; large?: string };
      return {
        id: String(m.id), title: title.english || title.romaji || title.native || "Anime",
        originalTitle: title.native ?? title.romaji ?? null,
        synopsis: typeof m.description === "string" ? m.description.replace(/<[^>]*>/g, "") : "",
        poster: cover.extraLarge ?? cover.large ?? null,
        backdrop: typeof m.bannerImage === "string" ? m.bannerImage : null,
        year: typeof m.seasonYear === "number" ? m.seasonYear : null,
        genres: Array.isArray(m.genres) ? m.genres.filter((x): x is string => typeof x === "string") : [],
        status: typeof m.status === "string" ? m.status.toLowerCase() : "desconocido",
        score: typeof m.averageScore === "number" ? m.averageScore / 10 : null
      };
    });
  } finally { clearTimeout(timer); }
}
