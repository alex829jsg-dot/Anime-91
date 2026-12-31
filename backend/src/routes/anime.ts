import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { db } from "../server/db.js";
import { catalogo, episodes, sourceMap } from "../db/schema.js";
import { asc, eq } from "drizzle-orm";
import { cached } from "../server/cache.js";
import { providers } from "../server/providers/providers.js";
import { env } from "../server/env.js";

const idSchema = z.object({ id: z.string().trim().min(1).max(180) });

async function resolveAnimeId(id: string): Promise<string | null> {
  const [byId] = await db.select({ id: catalogo.id }).from(catalogo).where(eq(catalogo.id, id)).limit(1);
  if (byId) return byId.id;
  const [mapping] = await db.select({ animeId: sourceMap.animeId }).from(sourceMap).where(eq(sourceMap.remoteSlug, id)).limit(1);
  return mapping?.animeId ?? null;
}

export async function animeRoutes(app: FastifyInstance): Promise<void> {
  app.get("/api/anime/:id", async (request, reply) => {
    const parsed = idSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(404).send({ error: "no_encontrado" });
    const animeId = await resolveAnimeId(parsed.data.id);
    if (!animeId) return reply.code(404).send({ error: "no_encontrado" });

    const item = await cached("anime:" + animeId, 21600, async () => {
      const [anime] = await db.select().from(catalogo).where(eq(catalogo.id, animeId)).limit(1);
      if (!anime) return null;
      const eps = await db.select().from(episodes).where(eq(episodes.animeId, anime.id)).orderBy(asc(episodes.numero));
      return {
        id: anime.id, titulo: anime.titulo, tituloOriginal: anime.tituloOriginal,
        sinopsis: anime.sinopsis, poster: anime.poster, backdrop: anime.backdrop,
        anio: anime.anio, generos: anime.generos, estado: anime.estado,
        puntuacion: anime.puntuacion,
        episodios: eps.map(e => ({ id: e.id, numero: e.numero, titulo: e.titulo, duracion: e.duracion, thumbnail: e.thumbnail }))
      };
    });
    if (!item) return reply.code(404).send({ error: "no_encontrado" });
    return item;
  });

  app.get("/api/anime/:id/episodios", async (request, reply) => {
    const parsed = idSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(404).send({ error: "no_encontrado" });
    const animeId = await resolveAnimeId(parsed.data.id);
    if (animeId) {
      const rows = await cached("anime-episodes:" + animeId, 300, () =>
        db.select().from(episodes).where(eq(episodes.animeId, animeId)).orderBy(asc(episodes.numero))
      );
      return { episodios: rows.map(e => ({ id: e.id, numero: e.numero, titulo: e.titulo, duracion: e.duracion, thumbnail: e.thumbnail })) };
    }

    // Provider fallback: the configured upstream must be owned or licensed by the operator.
    const provider = providers[0];
    if (!provider) return reply.code(404).send({ error: "no_encontrado" });
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), env.PROVIDER_TIMEOUT_MS);
    try {
      const anime = await provider.info(parsed.data.id, controller.signal);
      if (!anime) return reply.code(404).send({ error: "no_encontrado" });
      const remoteEpisodes = await provider.episodes(anime.slug, controller.signal);
      return {
        episodios: remoteEpisodes.map(e => ({
          id: provider.key + ":" + e.slug,
          numero: e.number,
          titulo: e.title,
          duracion: e.duration ?? null,
          thumbnail: e.thumbnail ?? null
        }))
      };
    } finally {
      clearTimeout(timer);
    }
  });
}
