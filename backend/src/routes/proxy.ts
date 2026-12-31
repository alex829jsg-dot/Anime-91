import type { FastifyInstance } from "fastify";
import { z } from "zod";
import { assertAllowedMediaUrl } from "../server/security/url.js";

export async function proxyRoutes(app: FastifyInstance): Promise<void> {
  app.get("/api/img", async (request, reply) => {
    const parsed = z.object({ u: z.string().url(), w: z.coerce.number().int().min(64).max(1600).default(800) }).safeParse(request.query);
    if (!parsed.success) return reply.code(400).send({ error: "solicitud_invalida" });
    let url: URL;
    try { url = assertAllowedMediaUrl(parsed.data.u); } catch { return reply.code(403).send({ error: "no_autorizado" }); }
    const response = await fetch(url, { headers: { "user-agent": "KuriKuri/1.0", accept: "image/avif,image/webp,image/*" }, signal: AbortSignal.timeout(6000), redirect: "error" });
    if (!response.ok || !response.headers.get("content-type")?.startsWith("image/")) return reply.code(404).send({ error: "no_encontrado" });
    reply.header("cache-control", "public, max-age=604800, stale-while-revalidate=86400");
    reply.header("content-type", response.headers.get("content-type")!);
    return reply.send(Buffer.from(await response.arrayBuffer()));
  });

  app.get("/api/hls", async (request, reply) => {
    const parsed = z.object({ u: z.string().url() }).safeParse(request.query);
    if (!parsed.success) return reply.code(400).send({ error: "solicitud_invalida" });
    let url: URL;
    try { url = assertAllowedMediaUrl(parsed.data.u); } catch { return reply.code(403).send({ error: "no_autorizado" }); }
    const response = await fetch(url, { headers: { "user-agent": "KuriKuri/1.0", accept: "*/*" }, signal: AbortSignal.timeout(8000), redirect: "error" });
    if (!response.ok) return reply.code(502).send({ error: "no_disponible" });
    const contentType = response.headers.get("content-type") ?? "";
    if (url.pathname.endsWith(".m3u8") || contentType.includes("mpegurl")) {
      const text = await response.text();
      const rewritten = text.split(/\r?\n/).map(line => {
        const trimmed = line.trim();
        if (!trimmed) return line;
        if (trimmed.startsWith("#")) {
          return line.replace(/URI="([^"]+)"/g, (_match, uri: string) => {
            const absolute = new URL(uri, url).toString();
            return 'URI="' + "/api/hls?u=" + encodeURIComponent(absolute) + '"';
          });
        }
        return "/api/hls?u=" + encodeURIComponent(new URL(trimmed, url).toString());
      }).join("\n");
      reply.header("content-type", "application/vnd.apple.mpegurl; charset=utf-8");
      reply.header("cache-control", "public, max-age=30, stale-while-revalidate=60");
      reply.header("access-control-allow-origin", "*");
      return reply.send(rewritten);
    }
    reply.header("content-type", contentType || "application/octet-stream");
    reply.header("cache-control", "public, max-age=300");
    reply.header("access-control-allow-origin", "*");
    return reply.send(Buffer.from(await response.arrayBuffer()));
  });
}
