/**
 * fcm.ts — Firebase Cloud Messaging integration
 *
 * Envía notificaciones push nativas a dispositivos Android (vecinos)
 * cuando se crea una alerta de pánico. Best-effort: si FCM no está
 * configurado, skipea con un warn de logger.
 *
 * Configuración requerida (en Render):
 *   FCM_SERVICE_ACCOUNT → JSON string de la cuenta de servicio de Firebase
 *     (Firebase Console → Project Settings → Service Accounts → Generate key)
 */
import { cert, getApps, initializeApp } from "firebase-admin/app";
import {
  getMessaging,
  type Message,
  type Messaging,
} from "firebase-admin/messaging";
import { logger } from "./logger";
import { toConditions, zoneTopicsWithin, type PanicRadius } from "./panicZones";

let messaging: Messaging | null = null;
let initFailed = false;

// firebase-admin 14 retiró la API `admin.apps` / `admin.messaging()`: con ella
// la inicialización fallaba siempre y no salía ninguna notificación.
function getMessenger(): Messaging | null {
  if (messaging || initFailed) return messaging;

  const raw = process.env.FCM_SERVICE_ACCOUNT;
  if (!raw) {
    logger.warn(
      "[FCM] FCM_SERVICE_ACCOUNT no configurada. Notificaciones push nativas desactivadas. " +
        "Las alertas de pánico solo llegarán por SSE (web).",
    );
    initFailed = true;
    return null;
  }

  try {
    const app =
      getApps()[0] ?? initializeApp({ credential: cert(JSON.parse(raw)) });
    messaging = getMessaging(app);
    logger.info("[FCM] Firebase Admin inicializado correctamente.");
  } catch (err) {
    logger.error({ err }, "[FCM] Error al inicializar Firebase Admin");
    initFailed = true;
  }
  return messaging;
}

const PANIC_LABELS: Record<string, string> = {
  robbery: "🚨 Robo cerca de ti",
  medical: "🏥 Emergencia médica cerca de ti",
  fight: "⚔️ Pelea cerca de ti",
  fire: "🔥 Incendio cerca de ti",
  missing_person: "🔍 Persona extraviada cerca de ti",
  other: "⚠️ Emergencia cerca de ti",
};

/** Si nadie lo recibió en 10 minutos, el aviso ya no sirve para actuar. */
const PANIC_TTL_MS = 10 * 60 * 1000;

interface PanicPush {
  id: number;
  type: string;
  latitude: number;
  longitude: number;
  sector: string;
  createdAt: Date;
}

/**
 * Mensajes para las zonas que toca el radio. Van solo con `data`: la app mide
 * su distancia exacta y decide si muestra el aviso.
 */
export function buildPanicMessages(
  alert: PanicPush,
  radiusM: PanicRadius,
): Message[] {
  const body =
    alert.type === "robbery" || alert.type === "fight"
      ? `${alert.sector}. Observa y avisa por dónde van. No te acerques ni los persigas.`
      : `${alert.sector}. Si puedes ayudar sin ponerte en riesgo, abre el mapa.`;
  const data = {
    type: "panic_alert",
    alertId: String(alert.id),
    alertType: alert.type,
    title: PANIC_LABELS[alert.type] ?? PANIC_LABELS.other,
    body,
    latitude: String(alert.latitude),
    longitude: String(alert.longitude),
    radiusM: String(radiusM),
    createdAt: alert.createdAt.toISOString(),
  };
  return toConditions(
    zoneTopicsWithin(alert.latitude, alert.longitude, radiusM),
  ).map((condition) => ({
    condition,
    data,
    android: { priority: "high", ttl: PANIC_TTL_MS },
  }));
}

/**
 * Avisa a los teléfonos dentro del radio. Nunca lanza.
 * @returns si Firebase aceptó el aviso para todas las zonas.
 */
export async function sendPanicAlertPush(
  alert: PanicPush,
  radiusM: PanicRadius,
): Promise<boolean> {
  const messenger = getMessenger();
  if (!messenger) return false;
  try {
    const result = await messenger.sendEach(buildPanicMessages(alert, radiusM));
    const failure = result.responses.find((response) => response.error);
    if (failure) {
      logger.error(
        { err: failure.error, alertId: alert.id, failed: result.failureCount },
        "[FCM] Parte de las zonas no recibió la alerta",
      );
      return false;
    }
    logger.info(
      { alertId: alert.id, radiusM },
      "[FCM] Alerta enviada a las zonas cercanas",
    );
    return true;
  } catch (err) {
    logger.error({ err, alertId: alert.id }, "[FCM] Error al enviar push");
    return false;
  }
}

/**
 * Envía una notificación push dirigida SOLO al vecino destinatario.
 * Bugfix 3: No usa topic del distrito — busca el fcmToken del usuario
 * en la tabla subscriptions y envía a token individual.
 * Si no hay token registrado, solo loggea y no envía nada.
 */
export async function sendMunicipalPushToUser(data: {
  userId: number;
  districtId: number;
  title: string;
  body: string;
  reportId: number;
}): Promise<void> {
  try {
    const messenger = getMessenger();
    if (!messenger) {
      logger.warn(
        { userId: data.userId },
        "[FCM] No disponible — push municipal no enviado",
      );
      return;
    }

    // Buscar token FCM del usuario en subscriptions
    const { subscriptionsTable } = await import("@workspace/db/schema");
    const { db } = await import("@workspace/db");
    const { eq, and } = await import("drizzle-orm");

    const [sub] = await db
      .select()
      .from(subscriptionsTable)
      .where(
        and(
          eq(subscriptionsTable.email, String(data.userId)),
          eq(subscriptionsTable.districtId, data.districtId),
          eq(subscriptionsTable.isActive, true),
        ),
      )
      .limit(1);

    const fcmToken = sub?.fcmToken;

    if (!fcmToken) {
      logger.warn(
        { userId: data.userId, reportId: data.reportId },
        "[FCM] Sin fcmToken registrado para este usuario — push no enviado. Solo notificación in-app.",
      );
      return;
    }

    await messenger.send({
      notification: { title: data.title, body: data.body },
      token: fcmToken,
      android: {
        priority: "high",
        notification: {
          channelId: "municipal-messages",
          priority: "high",
          visibility: "public",
          tag: `msg-${data.reportId}`,
        },
      },
      data: {
        type: "municipal_message",
        reportId: String(data.reportId),
        districtId: String(data.districtId),
      },
    });

    logger.info(
      { userId: data.userId, reportId: data.reportId },
      "[FCM] Push municipal enviado al vecino",
    );
  } catch (err) {
    logger.error(
      { err, reportId: data.reportId },
      "[FCM] Error al enviar push municipal (best-effort)",
    );
  }
}

/**
 * Envía un aviso push a un token individual (proximidad de servicios en vivo).
 * Best-effort: si FCM no está configurado o el token es inválido, solo loggea.
 * Devuelve true si se envió (para poder limpiar tokens muertos aguas arriba).
 */
export async function sendProximityPush(data: {
  token: string;
  title: string;
  body: string;
  districtId: number;
  providerType: string;
}): Promise<boolean> {
  try {
    const messenger = getMessenger();
    if (!messenger) return false;

    await messenger.send({
      notification: { title: data.title, body: data.body },
      token: data.token,
      android: {
        priority: "high",
        notification: {
          channelId: "live-services",
          priority: "high",
          visibility: "public",
          tag: `live-${data.providerType}`,
        },
      },
      data: {
        type: "live_proximity",
        providerType: data.providerType,
        districtId: String(data.districtId),
      },
    });
    return true;
  } catch (err) {
    logger.error(
      { err },
      "[FCM] Error al enviar push de proximidad (best-effort)",
    );
    return false;
  }
}
