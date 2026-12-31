import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { db } from "../server/db.js";
import { mediaSources, episodes } from "../db/schema.js";
import { and, asc, eq } from "drizzle-orm";
import { cached } from "../server/cache.js";
import { assertAllowedMediaUrl } from "../server/security/url.js";
import { env } from "../server/env.js";
import { providers } from "../server/providers/providers.js";

const episodeIdSchema = z.object({
  id: z.string().trim().min(1).max(300)
});

export async function episodeRoutes(app: FastifyInstance): Promise<void> {
  app.get("/api/episodio/:id/fuentes", async (request, reply) => {
    const parsed = episodeIdSchema.safeParse(request.params);
    if (!parsed.success) return reply.code(404).send({ error: "no_encontrado" });

    const episodeId = parsed.data.id;
    const result = await cached("fuentes:" + episodeId, 60, async () => {
      // Provider-backed episode IDs use the stable "providerKey:remoteSlug" form.
      if (!/^[0-9A-HJKMNP-TV-Z]{26}$/i.test(episodeId)) {
        const separator = episodeId.indexOf(":");
        if (separator < 1) return null;
        const providerKey = episodeId.slice(0, separator);
        const remoteSlug = episodeId.slice(separator + 1);
        const provider = providers.find(item => item.key === providerKey);
        if (!provider || !remoteSlug) return null;
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), env.PROVIDER_TIMEOUT_MS);
        try {
          const remoteSources = await provider.servers(remoteSlug, controller.signal);
          const fuentes = remoteSources.flatMap(source => {
            try {
              const upstream = assertAllowedMediaUrl(source.url);
              const playbackUrl = new URL("/api/hls", env.PUBLIC_BASE_URL);
              playbackUrl.searchParams.set("u", upstream.toString());
              return [{
                id: source.id,
                url: playbackUrl.toString(),
                audio: source.audio,
                calidad: source.quality
              }];
            } catch {
              return [];
            }
          });
          return { fuentes };
        } finally {
          clearTimeout(timer);
        }
      }
      const [episode] = await db
        .select({ id: episodes.id })
        .from(episodes)
        .where(eq(episodes.id, episodeId))
        .limit(1);

      if (!episode) return null;

      const rows = await db
        .select({
          id: mediaSources.id,
          url: mediaSources.url,
          audio: mediaSources.audio,
          calidad: mediaSources.calidad
        })
        .from(mediaSources)
        .where(and(eq(mediaSources.episodeId, episodeId), eq(mediaSources.enabled, true)))
        .orderBy(asc(mediaSources.calidad));

      const fuentes = rows.flatMap((source) => {
        const parsedAudio = z.enum(["sub", "lat"]).safeParse(source.audio);
        if (!parsedAudio.success) return [];

        try {
          // Only media origins explicitly configured by the owner can be played.
          const upstream = assertAllowedMediaUrl(source.url);
          const playbackUrl = new URL("/api/hls", env.PUBLIC_BASE_URL);
          playbackUrl.searchParams.set("u", upstream.toString());
          return [{
            id: source.id,
            url: playbackUrl.toString(),
            audio: parsedAudio.data,
            calidad: source.calidad
          }];
        } catch {
          return [];
        }
      });

      return { fuentes };
    });

    if (!result) return reply.code(404).send({ error: "no_encontrado" });
    return result;
  });
}
