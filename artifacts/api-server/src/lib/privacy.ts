/**
 * privacy.ts — Qué puede ver cada quién de un reporte o de una alerta.
 *
 * Fuente única de verdad del anonimato. Toda ruta que devuelva reportes o
 * alertas debe pasar por aquí en vez de decidirlo por su cuenta.
 *
 * Reglas:
 *  1. Las categorías reservadas (drogas, prostíbulos, bares, comercio ilícito)
 *     solo las ve el personal del distrito (moderador o superior) y su autor.
 *  2. `authorUserId` no sale nunca de la API: permitía unir una denuncia
 *     anónima con los demás reportes de la misma persona.
 *  3. Si el reporte es anónimo, nadie ve el nombre real (tampoco el personal) y
 *     el público recibe una ubicación aproximada (~100 m), sin dirección.
 */
import type { Request } from "express";
import { reportsTable } from "@workspace/db/schema";
import { and, eq, isNull, notInArray, or, type SQL } from "drizzle-orm";
import { checkTenant } from "../routes/tenant";
import { isModeratorLevel, isSuperAdmin } from "./roles";

export const RESERVED_CATEGORIES = [
  "informal_commerce",
  "prostitution",
  "drug_point",
  "bar_trouble",
] as const;

export function isReservedCategory(category: string): boolean {
  return (RESERVED_CATEGORIES as readonly string[]).includes(category);
}

function currentUserId(req: Request): number | null {
  const id = Number(req.jwtUser?.sub);
  return Number.isInteger(id) && id > 0 ? id : null;
}

/** Personal (moderador o superior) del distrito indicado. */
export function isStaffOf(req: Request, districtId: number): boolean {
  return isModeratorLevel(req.jwtUser?.role) && checkTenant(req, districtId);
}

/** Condición SQL con los reportes que puede ver quien hace la petición. */
export function visibleReports(req: Request): SQL | undefined {
  const user = req.jwtUser;
  if (isSuperAdmin(user?.role)) return isNull(reportsTable.deletedAt);

  const allowed: (SQL | undefined)[] = [
    notInArray(reportsTable.category, [...RESERVED_CATEGORIES]),
  ];
  const userId = currentUserId(req);
  if (userId) allowed.push(eq(reportsTable.authorUserId, userId));
  if (isModeratorLevel(user?.role) && user?.districtId) {
    allowed.push(eq(reportsTable.districtId, Number(user.districtId)));
  }
  return and(isNull(reportsTable.deletedAt), or(...allowed));
}

/** Misma regla que `visibleReports`, para un reporte ya cargado. */
export function canSeeReport(
  req: Request,
  report: {
    category: string;
    districtId: number;
    authorUserId: number | null;
    deletedAt?: string | null;
  },
): boolean {
  if (report.deletedAt) return false;
  if (!isReservedCategory(report.category)) return true;
  const userId = currentUserId(req);
  return (
    (userId !== null && report.authorUserId === userId) ||
    isStaffOf(req, report.districtId)
  );
}

/** ~100 m: ubica la cuadra, no la puerta de quien denuncia. */
export function approximate(coordinate: number): number {
  return Math.round(coordinate * 1000) / 1000;
}

interface PresentableReport {
  districtId: number;
  isAnonymous: boolean;
  latitude: number;
  longitude: number;
  address: string;
  authorName: string;
  authorUserId: number | null;
  panicAlertId?: number | null;
  contactPhone?: string | null;
  contactEmail?: string | null;
  deletedAt?: string | null;
  deletedBy?: string | null;
}

/** Quita de un reporte todo lo que quien hace la petición no debe ver. */
export function presentReport<T extends PresentableReport>(
  req: Request,
  report: T,
) {
  const {
    authorUserId,
    contactPhone,
    contactEmail,
    deletedAt: _deletedAt,
    deletedBy: _deletedBy,
    ...rest
  } = report;
  const userId = currentUserId(req);
  const isOwner = userId !== null && authorUserId === userId;
  const isStaff = isStaffOf(req, report.districtId);

  const seesContact = isOwner || (isStaff && !report.isAnonymous);
  const seesExactPlace = isOwner || isStaff || !report.isAnonymous;

  let authorName = report.isAnonymous ? "Anónimo" : report.authorName;
  // Alertas de pánico anteriores a la migración 0037: guardaban el nombre real.
  if (report.panicAlertId && !authorUserId && !isStaff) authorName = "Vecino";

  return {
    ...rest,
    authorName,
    latitude: seesExactPlace ? report.latitude : approximate(report.latitude),
    longitude: seesExactPlace
      ? report.longitude
      : approximate(report.longitude),
    address: seesExactPlace ? report.address : "",
    contactPhone: seesContact ? contactPhone : undefined,
    contactEmail: seesContact ? contactEmail : undefined,
  };
}

/**
 * Versión pública de una alerta de pánico. El nombre visible es el alias; el
 * nombre real y el teléfono solo los recibe el personal, por otra vía.
 */
export function presentAlert<
  T extends { id: number; authorName: string; authorUserId: number | null },
>(alert: T) {
  const { authorUserId, ...rest } = alert;
  return {
    ...rest,
    id: String(alert.id),
    // Sin autor registrado puede ser una fila antigua con el nombre real.
    authorName: authorUserId ? alert.authorName : "Vecino",
  };
}
