import "dotenv/config";
import { timingSafeEqual } from "node:crypto";
import * as Sentry from "@sentry/node";
import Fastify from "fastify";
import cors from "@fastify/cors";
import rateLimit from "@fastify/rate-limit";
import sensible from "@fastify/sensible";
import { env, corsOrigins } from "./server/env.js";
import { catalogRoutes } from "./routes/catalogo.js";
import { searchRoutes } from "./routes/buscar.js";
import { animeRoutes } from "./routes/anime.js";
import { episodeRoutes } from "./routes/episodio.js";
import { proxyRoutes } from "./routes/proxy.js";
import { healthRoutes } from "./routes/health.js";

if (env.SENTRY_DSN) {
  Sentry.init({ dsn: env.SENTRY_DSN, environment: env.NODE_ENV, tracesSampleRate: 0.1 });
}

const app = Fastify({ logger: true, bodyLimit: 1_048_576, requestTimeout: 15_000 });
await app.register(sensible);
await app.register(cors, { origin: corsOrigins.length ? corsOrigins : false });
await app.register(rateLimit, { max: 60, timeWindow: "1 minute" });

// Every application API route is protected. Keep /health public for deployment probes.
app.addHook("onRequest", async (request, reply) => {
  if (!request.url.startsWith("/api/")) return;
  // Mobile clients cannot keep a shared API secret. Public GET endpoints are read-only;
  // rate limiting and strict media-origin allowlists protect the playback surface.
  if (request.method === "GET" || request.method === "HEAD") return;

  const supplied = request.headers["x-internal-api-key"];
  if (typeof supplied !== "string") {
    return reply.code(401).send({ error: "no_autorizado" });
  }

  const expectedBuffer = Buffer.from(env.INTERNAL_API_KEY, "utf8");
  const suppliedBuffer = Buffer.from(supplied, "utf8");
  if (
    suppliedBuffer.length !== expectedBuffer.length ||
    !timingSafeEqual(suppliedBuffer, expectedBuffer)
  ) {
    return reply.code(401).send({ error: "no_autorizado" });
  }
});

await app.register(healthRoutes);
await app.register(catalogRoutes);
await app.register(searchRoutes);
await app.register(animeRoutes);
await app.register(episodeRoutes);
await app.register(proxyRoutes);
app.setNotFoundHandler((_request, reply) => reply.code(404).send({ error: "no_encontrado" }));
app.setErrorHandler((error, request, reply) => {
  request.log.error({ err: error }, "request failed");
  if (env.SENTRY_DSN) Sentry.captureException(error, { extra: { method: request.method, url: request.url } });
  if (!reply.sent) reply.code(500).send({ error: "no_disponible" });
});
await app.listen({ port: env.PORT, host: env.HOST });
