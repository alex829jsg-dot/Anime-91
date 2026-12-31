import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { db } from "../server/db.js";
import { catalogo, episodes } from "../db/schema.js";
import { eq, asc } from "drizzle-orm";
import { cached } from "../server/cache.js";
export async function animeRoutes(app: FastifyInstance): Promise<void> {
  app.get("/api/anime/:id", async (request, reply) => {
    const parsed = z.object({ id: z.string().regex(/^[0-9A-HJKMNP-TV-Z]{26}$/i) }).safeParse(request.params);
    if (!parsed.success) return reply.code(404).send({ error: "no_encontrado" });
    const item = await cached("anime:" + parsed.data.id, 21600, async () => {
      const [anime] = await db.select().from(catalogo).where(eq(catalogo.id, parsed.data.id)).limit(1);
      if (!anime) return null;
      const eps = await db.select().from(episodes).where(eq(episodes.animeId, anime.id)).orderBy(asc(episodes.numero));
      return { id: anime.id, titulo: anime.titulo, tituloOriginal: anime.tituloOriginal, sinopsis: anime.sinopsis, poster: anime.poster, backdrop: anime.backdrop, anio: anime.anio, generos: anime.generos, estado: anime.estado, puntuacion: anime.puntuacion, episodios: eps.map(e => ({ id: e.id, numero: e.numero, titulo: e.titulo, duracion: e.duracion, thumbnail: e.thumbnail })), fuentes: [] };
    });
    if (!item) return reply.code(404).send({ error: "no_encontrado" });
    return item;
  });
  app.get("/api/anime/:id/episodios", async (request, reply) => {
    const parsed = z.object({ id: z.string().regex(/^[0-9A-HJKMNP-TV-Z]{26}$/i) }).safeParse(request.params);
    if (!parsed.success) return reply.code(404).send({ error: "no_encontrado" });
    const rows = await db.select().from(episodes).where(eq(episodes.animeId, parsed.data.id)).orderBy(asc(episodes.numero));
    return { episodios: rows.map(e => ({ id: e.id, numero: e.numero, titulo: e.titulo, duracion: e.duracion, thumbnail: e.thumbnail })) };
  });
}
