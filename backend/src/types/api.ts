export type Audio = "sub" | "lat";
export interface EpisodioPublico {
  id: string; numero: number; titulo: string; duracion: number | null; thumbnail: string | null;
}
export interface FuentePublica {
  id: string; url: string; audio: Audio; calidad: string;
}
export interface AnimePublico {
  id: string; titulo: string; tituloOriginal: string | null; sinopsis: string;
  poster: string | null; backdrop: string | null; anio: number | null;
  generos: string[]; estado: string; puntuacion: number | null;
  episodios: EpisodioPublico[]; fuentes: FuentePublica[];
}
export interface ErrorPublico { error: "no_encontrado" | "solicitud_invalida" | "no_disponible" | "no_autorizado" }
