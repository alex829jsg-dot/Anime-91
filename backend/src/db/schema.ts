import { pgTable, text, integer, timestamp, jsonb, index, uniqueIndex, boolean, real } from "drizzle-orm/pg-core";

export const catalogo = pgTable("catalogo", {
  id: text("id").primaryKey(),
  titulo: text("titulo").notNull(),
  tituloOriginal: text("titulo_original"),
  sinopsis: text("sinopsis").notNull().default(""),
  poster: text("poster"),
  backdrop: text("backdrop"),
  anio: integer("anio"),
  generos: jsonb("generos").$type<string[]>().notNull().default([]),
  estado: text("estado").notNull().default("desconocido"),
  puntuacion: real("puntuacion"),
  metadataId: text("metadata_id"),
  metadataSource: text("metadata_source").notNull().default("anilist"),
  updatedAt: timestamp("updated_at", { withTimezone: true }).notNull().defaultNow()
}, table => ({
  titleIdx: index("catalogo_titulo_idx").on(table.titulo),
  metadataIdx: index("catalogo_metadata_idx").on(table.metadataId)
}));

export const sourceMap = pgTable("source_map", {
  id: text("id").primaryKey(),
  animeId: text("anime_id").notNull().references(() => catalogo.id, { onDelete: "cascade" }),
  providerKey: text("provider_key").notNull(),
  remoteSlug: text("remote_slug").notNull(),
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow()
}, table => ({
  providerSlugUnique: uniqueIndex("source_map_provider_slug_uq").on(table.providerKey, table.remoteSlug),
  animeIdx: index("source_map_anime_idx").on(table.animeId)
}));

export const cacheMeta = pgTable("cache_meta", {
  key: text("key").primaryKey(),
  etag: text("etag"),
  refreshedAt: timestamp("refreshed_at", { withTimezone: true }).notNull().defaultNow(),
  expiresAt: timestamp("expires_at", { withTimezone: true })
});

export const episodes = pgTable("episodios", {
  id: text("id").primaryKey(),
  animeId: text("anime_id").notNull().references(() => catalogo.id, { onDelete: "cascade" }),
  numero: real("numero").notNull(),
  titulo: text("titulo").notNull().default(""),
  duracion: integer("duracion"),
  thumbnail: text("thumbnail"),
  updatedAt: timestamp("updated_at", { withTimezone: true }).notNull().defaultNow()
}, table => ({ animeNumberIdx: uniqueIndex("episodios_anime_numero_uq").on(table.animeId, table.numero) }));

export const mediaSources = pgTable("fuentes_media", {
  id: text("id").primaryKey(),
  episodeId: text("episodio_id").notNull().references(() => episodes.id, { onDelete: "cascade" }),
  url: text("url").notNull(),
  audio: text("audio").notNull(),
  calidad: text("calidad").notNull(),
  enabled: boolean("enabled").notNull().default(true),
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow()
}, table => ({ episodeIdx: index("fuentes_episodio_idx").on(table.episodeId) }));
