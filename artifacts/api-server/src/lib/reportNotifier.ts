/** Envía un reporte al canal de Telegram de su distrito. Nunca lanza. */
import { db } from "@workspace/db";
import { districtsTable } from "@workspace/db/schema";
import { eq } from "drizzle-orm";
import { logger } from "./logger";
import { notifyReportToTelegram, type ReportForTelegram } from "./telegram";

export async function notifyDistrictChannel(
  report: ReportForTelegram & { districtId: number; district: string },
): Promise<void> {
  try {
    const [district] = await db
      .select({ chatId: districtsTable.telegramChatId })
      .from(districtsTable)
      .where(eq(districtsTable.id, report.districtId))
      .limit(1);
    await notifyReportToTelegram(
      { ...report, districtName: report.district },
      district?.chatId ?? null,
    );
  } catch (err) {
    logger.error({ err, reportId: report.id }, "Telegram notify failed");
  }
}
