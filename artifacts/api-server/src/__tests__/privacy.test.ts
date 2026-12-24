/**
 * Anonimato de punta a punta: qué recibe cada quién por la API real.
 * Requiere DATABASE_URL — se salta si no hay DB.
 */
import { describe, it, expect, beforeAll, beforeEach, vi } from "vitest";

const push = vi.hoisted(() => ({
  sendPanicAlertPush: vi.fn(async () => true),
}));
vi.mock("../lib/fcm", async (original) => ({
  ...(await original<typeof import("../lib/fcm")>()),
  sendPanicAlertPush: push.sendPanicAlertPush,
}));

const REAL_NAME = "Juana Prueba Quispe";
const PLACE = { latitude: -11.12234, longitude: -75.35567 };

describe.skipIf(!process.env.DATABASE_URL)("Anonimato", () => {
  let request: any;
  let app: any;
  let districtId: number;
  let neighborId: number;
  let drugReportId: string;
  let noiseReportId: string;
  const tokens: Record<string, string> = {};
  const tag = `priv${Date.now()}`;

  const as = (role: string) => ({ Authorization: `Bearer ${tokens[role]}` });
  const alert = (extra = {}) => ({
    type: "robbery",
    ...PLACE,
    sector: "Centro",
    districtId,
    ...extra,
  });

  beforeAll(async () => {
    app = (await import("../app")).default;
    request = (await import("supertest")).default;
    const { db } = await import("@workspace/db");
    const { usersTable, districtsTable } = await import("@workspace/db/schema");
    const jwt = (await import("jsonwebtoken")).default;

    const districts = await db
      .insert(districtsTable)
      .values(
        ["a", "b"].map((x) => ({
          slug: `${tag}-${x}`,
          name: `PRIV ${x}`,
          province: "T",
          department: "T",
          telegramLinkCode: `${tag}-${x}`,
        })),
      )
      .returning();
    districtId = districts[0].id;

    const people = [
      { key: "neighbor", role: "user", district: districts[0].id },
      { key: "other", role: "user", district: districts[0].id },
      { key: "suspended", role: "user", district: districts[0].id },
      { key: "moderator", role: "moderator", district: districts[0].id },
      { key: "admin", role: "admin", district: districts[0].id },
      { key: "foreignAdmin", role: "admin", district: districts[1].id },
    ] as const;
    for (const person of people) {
      const [user] = await db
        .insert(usersTable)
        .values({
          name: person.key === "neighbor" ? REAL_NAME : person.key,
          email: `${tag}_${person.key}@t.pe`,
          phone: "999000111",
          role: person.role,
          sector: "Centro",
          district: "PRIV",
          districtId: person.district,
          suspendedUntil:
            person.key === "suspended"
              ? new Date(Date.now() + 86_400_000)
              : null,
        })
        .returning();
      if (person.key === "neighbor") neighborId = user.id;
      tokens[person.key] = jwt.sign(
        {
          sub: String(user.id),
          role: person.role,
          districtId: person.district,
        },
        process.env.JWT_SECRET!,
        { expiresIn: "1h" },
      );
    }

    const report = async (category: string, isAnonymous: boolean) => {
      const res = await request(app)
        .post("/api/reports")
        .set(as("neighbor"))
        .send({
          title: `${tag} ${category}`,
          description: "Descripción de prueba suficiente",
          category,
          urgency: "high",
          isAnonymous,
          ...PLACE,
          address: "Jr. Secreto 123",
          sector: "Centro",
        });
      expect(res.status).toBe(201);
      return res.body.id as string;
    };
    drugReportId = await report("drug_point", false);
    noiseReportId = await report("noise", true);
    await report("water_cut", false);
  });

  beforeEach(() => push.sendPanicAlertPush.mockClear());

  const publicUrls = () => [
    `/api/reports?districtId=${districtId}`,
    `/api/reports/nearby?districtId=${districtId}&lat=${PLACE.latitude}&lng=${PLACE.longitude}&radius=1000`,
    `/api/activity?districtId=${districtId}`,
    `/api/embed/map?district=${tag}-a`,
  ];

  it.each(["", "other", "foreignAdmin"])(
    "una denuncia reservada no le aparece a '%s'",
    async (role) => {
      const headers = role ? as(role) : {};
      for (const url of publicUrls()) {
        const res = await request(app).get(url).set(headers);
        expect(res.status, url).toBe(200);
        expect(res.text, url).not.toContain("drug_point");
      }
      for (const path of ["", "/timeline"]) {
        const res = await request(app)
          .get(`/api/reports/${drugReportId}${path}`)
          .set(headers);
        expect(res.status).toBe(404);
      }
    },
  );

  it.each(["moderator", "admin", "neighbor"])(
    "la denuncia reservada sí le aparece a '%s'",
    async (role) => {
      const res = await request(app)
        .get(`/api/reports/${drugReportId}`)
        .set(as(role));
      expect(res.status).toBe(200);
      expect(res.body.authorName).toBe("Anónimo");
      expect(res.body.latitude).toBeCloseTo(PLACE.latitude, 4);
    },
  );

  it("ninguna respuesta pública permite saber quién reportó", async () => {
    for (const url of publicUrls()) {
      const res = await request(app).get(url);
      expect(res.text, url).not.toContain("authorUserId");
      expect(res.text, url).not.toContain(REAL_NAME);
    }
  });

  it("el reporte anónimo sale con ubicación aproximada y sin dirección", async () => {
    const anyone = await request(app).get(`/api/reports/${noiseReportId}`);
    expect(anyone.body.latitude).toBe(-11.122);
    expect(anyone.body.longitude).toBe(-75.356);
    expect(anyone.body.address).toBe("");

    const staff = await request(app)
      .get(`/api/reports/${noiseReportId}`)
      .set(as("moderator"));
    expect(staff.body.latitude).toBeCloseTo(PLACE.latitude, 4);
    expect(staff.body.address).toBe("Jr. Secreto 123");
  });

  it("la búsqueda no confirma la dirección de un reporte anónimo", async () => {
    const url = `/api/reports?districtId=${districtId}&q=Secreto%20123`;
    const anyone = await request(app).get(url);
    expect(anyone.body.reports.map((r: any) => r.category)).toEqual([
      "water_cut",
    ]);
    const staff = await request(app).get(url).set(as("moderator"));
    expect(staff.body.reports).toHaveLength(3);
  });

  it("quien modera no ve el nombre de un denunciante anónimo", async () => {
    await request(app)
      .patch(`/api/reports/${drugReportId}`)
      .set(as("moderator"))
      .send({ status: "reviewing" })
      .expect(200);
    const res = await request(app)
      .get("/api/reports/reviewing")
      .set(as("admin"));
    expect(res.status).toBe(200);
    expect(res.text).toContain("drug_point");
    expect(res.text).not.toContain(REAL_NAME);
    expect(res.text).not.toContain("authorUserId");
  });

  it("el historial público no muestra el correo del personal", async () => {
    await request(app)
      .patch(`/api/reports/${noiseReportId}`)
      .set(as("moderator"))
      .send({ status: "reviewing" })
      .expect(200);
    const url = `/api/reports/${noiseReportId}/timeline`;
    const anyone = await request(app).get(url);
    expect(anyone.body.entries.length).toBeGreaterThan(0);
    expect(anyone.text).not.toContain("@t.pe");
    const staff = await request(app).get(url).set(as("moderator"));
    expect(staff.text).toContain("@t.pe");
  });

  it("no publica los códigos de Telegram de los distritos", async () => {
    for (const url of [
      "/api/districts",
      "/api/districts/nearby?lat=-11.12&lng=-75.35",
    ]) {
      const res = await request(app).get(url);
      expect(res.status).toBe(200);
      expect(res.text).not.toMatch(/telegram/i);
    }
  });

  it("la alerta con cuenta avisa a los vecinos y oculta el nombre real", async () => {
    const res = await request(app)
      .post("/api/panic-alerts")
      .set(as("neighbor"))
      .send(alert({ authorName: REAL_NAME }));
    expect(res.status).toBe(201);
    expect(res.body.neighborsNotified).toBe(true);
    expect(push.sendPanicAlertPush).toHaveBeenCalledWith(
      expect.objectContaining({ authorUserId: neighborId }),
      2000,
    );

    const url = `/api/panic-alerts?districtId=${districtId}`;
    const anyone = await request(app).get(url);
    expect(anyone.body.alerts[0].authorName).toMatch(/^Vecino \d{6}$/);
    expect(anyone.text).not.toContain(REAL_NAME);
    expect(anyone.text).not.toMatch(/authorUserId|reporter/);

    const staff = await request(app).get(url).set(as("moderator"));
    expect(staff.body.alerts[0]).toMatchObject({
      reporterName: REAL_NAME,
      reporterPhone: "999000111",
    });
  });

  it("no afirma que avisó a los vecinos si Firebase no lo envió", async () => {
    push.sendPanicAlertPush.mockResolvedValueOnce(false);
    const res = await request(app)
      .post("/api/panic-alerts")
      .set(as("other"))
      .send(alert({ type: "fight" }));
    expect(res.status).toBe(201);
    expect(res.body.neighborsNotified).toBe(false);
  });

  it("reenviar la misma alerta no la duplica ni avisa dos veces", async () => {
    const res = await request(app)
      .post("/api/panic-alerts")
      .set(as("neighbor"))
      .send(alert());
    expect(res.status).toBe(200);
    expect(res.body.duplicate).toBe(true);
    expect(push.sendPanicAlertPush).not.toHaveBeenCalled();
  });

  it.each([
    ["sin cuenta", ""],
    ["suspendido", "suspended"],
  ])("un vecino %s registra la alerta sin aviso masivo", async (_, role) => {
    const res = await request(app)
      .post("/api/panic-alerts")
      .set(role ? as(role) : {})
      .send(alert({ type: "fire", authorName: "Nombre Inventado" }));
    expect([200, 201]).toContain(res.status);
    expect(res.body.authorName).not.toBe("Nombre Inventado");
    expect(res.body.neighborsNotified).toBe(false);
    expect(push.sendPanicAlertPush).not.toHaveBeenCalled();
  });

  it.each([
    ["", 401],
    ["neighbor", 403],
    ["foreignAdmin", 403],
    ["admin", 201],
  ])(
    "teléfonos del distrito: '%s' recibe %i al agregar uno",
    async (role, status) => {
      await request(app)
        .post("/api/district-resources")
        .set(role ? as(role) : {})
        .send({ districtId, type: "police", name: "Serenazgo", phone: "999" })
        .expect(status);
    },
  );

  it("guarda el teléfono que se da al registrarse", async () => {
    const { db } = await import("@workspace/db");
    const { usersTable } = await import("@workspace/db/schema");
    const { eq } = await import("drizzle-orm");
    const email = `${tag}_phone@t.pe`;
    await request(app)
      .post("/api/auth/register")
      .send({
        name: "Con Teléfono",
        email,
        password: "Prueba123x",
        sector: "Centro",
        district: "PRIV a",
        phone: "987654321",
        privacyConsent: true,
      })
      .expect(201);
    const [user] = await db
      .select()
      .from(usersTable)
      .where(eq(usersTable.email, email));
    expect(user.phone).toBe("987654321");
  });

  it("mirar las alertas no gasta el cupo para enviar una", async () => {
    for (let i = 0; i < 6; i++) {
      await request(app)
        .get(`/api/panic-alerts?districtId=${districtId}`)
        .expect(200);
    }
    const res = await request(app)
      .post("/api/panic-alerts")
      .send(alert({ type: "medical" }));
    expect(res.status).toBe(201);
  });
});
