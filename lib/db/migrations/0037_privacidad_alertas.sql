-- Migration 0037: Autor interno de las alertas de pánico y códigos de Telegram.
--
-- `run_all_migrations.js` ejecuta todos los archivos en cada despliegue, así
-- que cada sentencia debe poder repetirse sin efecto.

-- 1) Autor de la alerta. `author_name` pasa a guardar solo el alias público; el
--    nombre real se consulta por aquí y solo lo ve el personal del distrito.
ALTER TABLE "panic_alerts"
  ADD COLUMN IF NOT EXISTS "author_user_id" integer REFERENCES "users"("id");
--> statement-breakpoint

-- 2) Los códigos de vinculación de 8 caracteres salían en GET /api/districts,
--    que es público. Se reemplazan por otros de 12. Los canales ya vinculados
--    siguen funcionando.
UPDATE "districts"
SET "telegram_link_code" =
  upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 12))
WHERE length("telegram_link_code") <= 8;
