import { z } from "zod";

const schema = z.object({
  NODE_ENV: z.enum(["development", "test", "production"]).default("development"),
  PORT: z.coerce.number().int().positive().default(8787),
  HOST: z.string().default("0.0.0.0"),
  PUBLIC_BASE_URL: z.string().url(),
  DATABASE_URL: z.string().min(1),
  UPSTASH_REDIS_REST_URL: z.string().url().optional().or(z.literal("")),
  UPSTASH_REDIS_REST_TOKEN: z.string().optional(),
  TMDB_API_KEY: z.string().optional(),
  SENTRY_DSN: z.string().url().optional().or(z.literal("")),
  INTERNAL_API_KEY: z.string().min(24),
  MEDIA_ALLOWED_ORIGINS: z.string().default(""),
  PROVIDER_BASE_URL: z.string().url().optional(),
  PROVIDER_TIMEOUT_MS: z.coerce.number().int().positive().max(20000).default(6000),
  CORS_ORIGINS: z.string().default("")
});
const parsed = schema.safeParse(process.env);
if (!parsed.success) throw new Error("Configuración inválida: " + parsed.error.issues.map(x => x.path.join(".")).join(", "));
export const env = parsed.data;
export const mediaAllowedOrigins = new Set(env.MEDIA_ALLOWED_ORIGINS.split(",").map(x => x.trim()).filter(Boolean).map(x => new URL(x).origin));
export const corsOrigins = env.CORS_ORIGINS.split(",").map(x => x.trim()).filter(Boolean);
