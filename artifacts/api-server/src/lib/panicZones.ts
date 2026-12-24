/**
 * panicZones.ts — Avisar solo a quien está a 1 o 2 km de una alerta.
 *
 * El mapa se divide en celdas de 0.01° (~1.1 km) y cada celda es un tema de
 * Firebase. El teléfono calcula en qué celda está y se suscribe él mismo, así
 * que el servidor nunca sabe dónde está cada vecino. Al llegar el aviso, el
 * teléfono mide la distancia exacta y lo muestra solo si está dentro del radio.
 *
 * La app Android debe usar EXACTAMENTE la fórmula de `zoneTopic`.
 */
const CELLS_PER_DEGREE = 100;
const METERS_PER_DEGREE = 111_320;

/** Firebase admite como máximo 5 temas por condición. */
const MAX_TOPICS_PER_CONDITION = 5;

export const PANIC_RADII_M = [1000, 2000] as const;
export type PanicRadius = (typeof PANIC_RADII_M)[number];

/** Un ladrón se mueve rápido: el robo avisa más lejos. */
export function defaultRadius(alertType: string): PanicRadius {
  return alertType === "robbery" ? 2000 : 1000;
}

function cellRow(lat: number): number {
  return Math.floor((lat + 90) * CELLS_PER_DEGREE);
}
function cellColumn(lng: number): number {
  return Math.floor((lng + 180) * CELLS_PER_DEGREE);
}
function topicName(row: number, column: number): string {
  return `panico-${row}-${column}`;
}

/** Tema de la celda que contiene el punto. */
export function zoneTopic(lat: number, lng: number): string {
  return topicName(cellRow(lat), cellColumn(lng));
}

/** Temas de todas las celdas que el círculo toca, aunque sea en parte. */
export function zoneTopicsWithin(
  lat: number,
  lng: number,
  radiusM: number,
): string[] {
  const metersPerLng = METERS_PER_DEGREE * Math.cos((lat * Math.PI) / 180);
  const dLat = radiusM / METERS_PER_DEGREE;
  const dLng = radiusM / metersPerLng;
  const topics: string[] = [];

  for (let row = cellRow(lat - dLat); row <= cellRow(lat + dLat); row++) {
    for (
      let column = cellColumn(lng - dLng);
      column <= cellColumn(lng + dLng);
      column++
    ) {
      // Punto de la celda más cercano al centro del círculo.
      const south = row / CELLS_PER_DEGREE - 90;
      const west = column / CELLS_PER_DEGREE - 180;
      const nearLat = clamp(lat, south, south + 1 / CELLS_PER_DEGREE);
      const nearLng = clamp(lng, west, west + 1 / CELLS_PER_DEGREE);
      const distance = Math.hypot(
        (nearLat - lat) * METERS_PER_DEGREE,
        (nearLng - lng) * metersPerLng,
      );
      if (distance <= radiusM) topics.push(topicName(row, column));
    }
  }
  return topics;
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(Math.max(value, min), max);
}

/** Agrupa los temas en condiciones que Firebase acepta. */
export function toConditions(topics: string[]): string[] {
  const conditions: string[] = [];
  for (let i = 0; i < topics.length; i += MAX_TOPICS_PER_CONDITION) {
    conditions.push(
      topics
        .slice(i, i + MAX_TOPICS_PER_CONDITION)
        .map((topic) => `'${topic}' in topics`)
        .join(" || "),
    );
  }
  return conditions;
}
