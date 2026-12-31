import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { cached } from "../server/cache.js";
import { db } from "../server/db.js";
import { catalogo } from "../db/schema.js";
import { desc } from "drizzle-orm";

export async function catalogRoutes(app: FastifyInstance): Promise<void> {
  app.get("/api/catalogo", async (request, reply) => {
    const parsed = z.object({ genero: z.string().max(50).optional(), pagina: z.coerce.number().int().min(1).max(500).default(1) }).safeParse(request.query);
    if (!parsed.success) return reply.code(400).send({ error: "solicitud_invalida" });
    const { pagina } = parsed.data;
    const items = await cached("catalogo:" + pagina + ":" + (parsed.data.genero ?? ""), 600, async () =>
      db.select().from(catalogo).orderBy(desc(catalogo.updatedAt)).limit(24).offset((pagina - 1) * 24));
    const filtered = parsed.data.genero ? items.filter(item => item.generos.includes(parsed.data.genero!)) : items;
    return { pagina, resultados: filtered.map(x => ({ id: x.id, titulo: x.titulo, tituloOriginal: x.tituloOriginal, sinopsis: x.sinopsis, poster: x.poster, backdrop: x.backdrop, anio: x.anio, generos: x.generos, estado: x.estado, puntuacion: x.puntuacion, episodios: [], fuentes: [] })) };
  });
}
