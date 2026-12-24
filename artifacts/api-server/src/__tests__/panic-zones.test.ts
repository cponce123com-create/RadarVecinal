import { describe, it, expect } from "vitest";
import { toConditions, zoneTopic, zoneTopicsWithin } from "../lib/panicZones";
import { buildPanicMessages } from "../lib/fcm";

const PLAZA = { lat: -11.1223, lng: -75.356 };

/** Punto a `meters` de la plaza en la dirección indicada (grados). */
function pointAt(meters: number, bearing: number) {
  const angle = (bearing * Math.PI) / 180;
  return {
    lat: PLAZA.lat + (meters * Math.cos(angle)) / 111_320,
    lng:
      PLAZA.lng +
      (meters * Math.sin(angle)) /
        (111_320 * Math.cos((PLAZA.lat * Math.PI) / 180)),
  };
}

describe("zonas de las alertas de pánico", () => {
  it.each([1000, 2000])(
    "todo vecino a menos de %i m está suscrito a una zona avisada",
    (radius) => {
      const topics = zoneTopicsWithin(PLAZA.lat, PLAZA.lng, radius);
      for (let bearing = 0; bearing < 360; bearing += 5) {
        for (const meters of [0, radius / 2, radius - 5]) {
          const neighbor = pointAt(meters, bearing);
          expect(topics).toContain(zoneTopic(neighbor.lat, neighbor.lng));
        }
      }
    },
  );

  // La app Android comprueba estos mismos valores en PanicZonesTest.kt.
  it("calcula la misma zona que la app Android", () => {
    expect(zoneTopic(-11.1223, -75.356)).toBe("panico-7887-10464");
    expect(zoneTopic(-12.0433, -76.9719)).toBe("panico-7795-10302");
  });

  it("no despierta teléfonos que están lejos", () => {
    const topics = zoneTopicsWithin(PLAZA.lat, PLAZA.lng, 1000);
    const farAway = pointAt(4000, 45);
    expect(topics).not.toContain(zoneTopic(farAway.lat, farAway.lng));
  });

  it("respeta el máximo de 5 temas por condición de Firebase", () => {
    const topics = zoneTopicsWithin(PLAZA.lat, PLAZA.lng, 2000);
    const conditions = toConditions(topics);
    for (const condition of conditions) {
      expect(condition.split(" || ").length).toBeLessThanOrEqual(5);
    }
    expect(conditions.join(" || ").split(" || ")).toHaveLength(topics.length);
  });

  it("el aviso no lleva el nombre de quien lo envió", () => {
    const messages = buildPanicMessages(
      {
        id: 7,
        type: "robbery",
        latitude: PLAZA.lat,
        longitude: PLAZA.lng,
        sector: "Centro",
        createdAt: new Date(),
        authorName: "Vecino 123456",
      } as Parameters<typeof buildPanicMessages>[0],
      2000,
    );
    expect(messages.length).toBeGreaterThan(0);
    expect(messages[0].data).toMatchObject({ alertId: "7", radiusM: "2000" });
    expect(messages[0].data?.body).toContain("No te acerques");
    expect(JSON.stringify(messages)).not.toContain("Vecino 123456");
  });
});
