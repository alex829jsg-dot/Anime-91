CREATE TABLE IF NOT EXISTS catalogo (
  id text PRIMARY KEY,
  titulo text NOT NULL,
  titulo_original text,
  sinopsis text NOT NULL DEFAULT '',
  poster text,
  backdrop text,
  anio integer,
  generos jsonb NOT NULL DEFAULT '[]'::jsonb,
  estado text NOT NULL DEFAULT 'desconocido',
  puntuacion real,
  metadata_id text,
  metadata_source text NOT NULL DEFAULT 'anilist',
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS catalogo_titulo_idx ON catalogo (titulo);
CREATE INDEX IF NOT EXISTS catalogo_metadata_idx ON catalogo (metadata_id);

CREATE TABLE IF NOT EXISTS source_map (
  id text PRIMARY KEY,
  anime_id text NOT NULL REFERENCES catalogo(id) ON DELETE CASCADE,
  provider_key text NOT NULL,
  remote_slug text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS source_map_provider_slug_uq ON source_map(provider_key, remote_slug);
CREATE INDEX IF NOT EXISTS source_map_anime_idx ON source_map(anime_id);

CREATE TABLE IF NOT EXISTS cache_meta (
  key text PRIMARY KEY,
  etag text,
  refreshed_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz
);

CREATE TABLE IF NOT EXISTS episodios (
  id text PRIMARY KEY,
  anime_id text NOT NULL REFERENCES catalogo(id) ON DELETE CASCADE,
  numero real NOT NULL,
  titulo text NOT NULL DEFAULT '',
  duracion integer,
  thumbnail text,
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT episodios_anime_numero_uq UNIQUE (anime_id, numero)
);
CREATE TABLE IF NOT EXISTS fuentes_media (
  id text PRIMARY KEY,
  episodio_id text NOT NULL REFERENCES episodios(id) ON DELETE CASCADE,
  url text NOT NULL,
  audio text NOT NULL CHECK (audio IN ('sub', 'lat')),
  calidad text NOT NULL,
  enabled boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS fuentes_episodio_idx ON fuentes_media(episodio_id);
