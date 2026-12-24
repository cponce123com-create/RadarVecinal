/**
 * neighborAlias.ts — Nombre público de un vecino.
 *
 * Es su alias si eligió uno o "Vecino 123456". Nunca su nombre real.
 */
import { db } from "@workspace/db";
import { usersTable } from "@workspace/db/schema";
import { eq } from "drizzle-orm";

export async function getNeighborAlias(user: {
  id: number;
  alias: string | null;
  vecinoId: number | null;
}): Promise<string> {
  let vecinoId = user.vecinoId;
  if (!vecinoId) {
    // Determinista, de 6 dígitos (100000–999999).
    vecinoId = (user.id * 982451653 + 1610612741) % 1000000;
    if (vecinoId < 100000) vecinoId += 100000;
    await db
      .update(usersTable)
      .set({ vecinoId })
      .where(eq(usersTable.id, user.id));
  }
  return user.alias?.trim() || `Vecino ${String(vecinoId).padStart(6, "0")}`;
}
