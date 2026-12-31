# Kuri Kuri Content API

Backend independiente para Kuri Kuri Android. El cliente consume únicamente rutas propias bajo `/api/*`. Diseñado para metadatos y vídeo alojado en infraestructura propia o con licencia. No incluye scrapers ni redistribución de fuentes de terceros.

## Stack
Node.js 20+, Fastify 5, TypeScript estricto, PostgreSQL, Drizzle ORM, Redis REST de Upstash opcional y AniList GraphQL para metadatos.

## Desarrollo
```bash
cd backend
cp .env.example .env
npm install
npm run typecheck
npm run build
npm run dev
```
Crea la base PostgreSQL y aplica la migración `migrations/0001_initial.sql`.

## Variables
- `DATABASE_URL`: conexión PostgreSQL.
- `INTERNAL_API_KEY`: secreto de al menos 24 caracteres enviado en `x-internal-api-key`.
- `UPSTASH_REDIS_REST_URL` y `UPSTASH_REDIS_REST_TOKEN`: caché opcional.
- `MEDIA_ALLOWED_ORIGINS`: orígenes HTTPS propios/autorizados para proxy HLS e imágenes.
- `PROVIDER_BASE_URL`: base URL de una API de contenido propia o licenciada que implemente exactamente el contrato del adaptador en `src/server/providers/http-provider.ts`.
- `CORS_ORIGINS`: orígenes frontend permitidos.
- `PUBLIC_BASE_URL`, `PORT`, `HOST`, `PROVIDER_TIMEOUT_MS`.
- `TMDB_API_KEY`: reservado para integración TMDB; la búsqueda de metadatos actual usa AniList.

No configures una API externa solo por conocer su dominio: primero hay que confirmar sus rutas, formato JSON, autenticación y permisos. El adaptador actual espera `v1/search?q=`, `v1/anime/:slug`, `v1/anime/:slug/episodes`, `v1/episodes/:slug/servers` y `v1/servers/:id/resolve`. Si el proveedor usa otro contrato, necesita un adaptador específico; no se deben inventar endpoints.

## API
- `GET /health`
- `GET /api/catalogo?genero=&pagina=`
- `GET /api/buscar?q=`
- `GET /api/anime/:id`
- `GET /api/anime/:id/episodios`
- `GET /api/episodio/:id/fuentes` — devuelve fuentes activas con `id`, `audio` (`sub`/`lat`), `calidad` y una URL de reproducción propia bajo `/api/hls`; nunca devuelve la URL upstream directamente.
- `GET /api/img?u=`
- `GET /api/hls?u=`

Las rutas de lectura `GET /api/*` son públicas y están limitadas por rate-limit para que la app Android no tenga que incluir un secreto compartido dentro del APK. Cualquier futura ruta que modifique datos debe exigir `x-internal-api-key`. El proxy valida el origen contra `MEDIA_ALLOWED_ORIGINS` para reducir SSRF. Para que un episodio se pueda reproducir, debe existir en `fuentes_media` una fuente habilitada con URL HTTPS alojada en un origen autorizado. El endpoint de fuentes filtra entradas inválidas y construye la URL pública de reproducción usando `PUBLIC_BASE_URL`. El cliente Android consulta estos endpoints públicos de solo lectura. Los IDs de episodios del proveedor se representan como `primary:remote-episode-slug` y se resuelven en el backend.

## Despliegue
Usa un servicio Node persistente en Railway u otro host compatible. Directorio raíz: `backend`; build: `npm run build`; start: `npm start`. Define las variables y aplica la migración antes de arrancar. El backend no está desplegado automáticamente por este repositorio: requiere infraestructura y secretos del propietario.

## Android playback client
El reproductor Android usa Media3/ExoPlayer y consulta el backend propio. Define la URL pública real del backend al generar el APK:

```bash
gradle assembleDebug -PCONTENT_API_BASE_URL=https://api.tu-dominio.example
```

No hay un host de backend predeterminado: si se omite la propiedad, el reproductor muestra un error claro de configuración en vez de enviar peticiones de episodios a una API ajena que no implementa estas rutas. Configura `PROVIDER_BASE_URL` y `MEDIA_ALLOWED_ORIGINS` en el backend con una API de contenido y un host de medios propios o licenciados.
