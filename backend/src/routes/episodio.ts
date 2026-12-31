import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { db } from "../server/db.js";
import { mediaSources } from "../db/schema.js";
import { eq, and } from "drizzle-orm";
import { cached } from "../server/cache.js";
export async function episodeRoutes(app: FastifyInstance): Promise<void> {
  app.get("/api/episodio/:id/fuentes", async (request, reply) => {
    const parsed = z.object({ id: z.string().regex(/^[0-9A-HJKMNP-TV-Z]{26}$/i) }).safeParse(request.params);
    if (!parsed.success) return reply.code(404).send({ error: "no_encontrado" });
    const sources = await cached("fuentes:" + parsed.data.id, 900, () =>
      db.select().from(mediaSources).where(and(eq(mediaSources.episodeId, parsed.data.id), eq(mediaSources.enabled, true))));
    return { fuentes: sources.map(s => ({ id: s.id, url: s.url, audio: s.audio, calidad: s.calidad })) };
  });
}
