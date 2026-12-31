import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { cached } from "../server/cache.js";
import { db } from "../server/db.js";
import { catalogo } from "../db/schema.js";
import { ilike } from "drizzle-orm";
export async function searchRoutes(app: FastifyInstance): Promise<void> {
  app.get("/api/buscar", async (request, reply) => {
    const parsed = z.object({ q: z.string().trim().min(2).max(100) }).safeParse(request.query);
    if (!parsed.success) return reply.code(400).send({ error: "solicitud_invalida" });
    const rows = await cached("buscar:" + parsed.data.q.toLowerCase(), 600, () =>
      db.select().from(catalogo).where(ilike(catalogo.titulo, "%" + parsed.data.q.replace(/[%_]/g, "") + "%")).limit(30));
    return { resultados: rows.map(x => ({ id: x.id, titulo: x.titulo, tituloOriginal: x.tituloOriginal, sinopsis: x.sinopsis, poster: x.poster, backdrop: x.backdrop, anio: x.anio, generos: x.generos, estado: x.estado, puntuacion: x.puntuacion, episodios: [], fuentes: [] })) };
  });
}
