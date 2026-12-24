#!/usr/bin/env bash
# Instala la app en el emulador y hace el recorrido de un vecino contra un
# servidor real (el de este repositorio, corriendo en la misma máquina).
set -euo pipefail
cd "$(dirname "$0")/.."

PAQUETE=pe.miradar.vecinal
REPO="$(cd .. && pwd)"
FIN="$(mktemp -u)"

encender_servidor() {
  (cd "$REPO" && exec node artifacts/api-server/dist/index.mjs) >>/tmp/servidor.log 2>&1 &
}

esperar_servidor() {
  for _ in $(seq 30); do
    curl -sf http://localhost:3000/api/healthz >/dev/null && return
    sleep 1
  done
  cat /tmp/servidor.log
  return 1
}

# am instrument termina en 0 aunque falle la prueba: hay que leer su salida.
probar() {
  timeout 600 adb shell am instrument -w -e class "$PAQUETE.$1" \
    "$PAQUETE.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/prueba.txt
  grep -q "^OK (" /tmp/prueba.txt
}

# Las capturas salen por el registro para poder revisarlas sin descargar nada.
mostrar_capturas() {
  for foto in $(adb shell run-as $PAQUETE ls files/capturas 2>/dev/null | tr -d '\r'); do
    echo "CAPTURA $foto $(adb exec-out run-as $PAQUETE cat "files/capturas/$foto" | base64 -w0)"
  done
}

al_terminar() {
  local codigo=$?
  # Lo que siga vivo mantiene abierta la salida y GitHub nunca da por terminado
  # el paso.
  touch "$FIN"
  pkill -f api-server/dist/index.mjs || true
  mostrar_capturas || true
  if [ $codigo -ne 0 ]; then
    adb logcat -d -t 400 '*:E' | tail -120 || true
    tail -30 /tmp/servidor.log || true
  fi
}
trap al_terminar EXIT

encender_servidor
esperar_servidor

adb shell settings put secure location_mode 3
adb emu geo fix -75.3560 -11.1223
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
(until [ -e "$FIN" ]; do
  adb emu geo fix -75.3560 -11.1223 || true
  sleep 2
done) >/dev/null 2>&1 &

probar NeighborJourneyTest

pkill -f api-server/dist/index.mjs
(sleep 45; encender_servidor) >/dev/null 2>&1 &
probar PanicWithoutServerTest

echo "── Lo que quedó en el servidor ──"
psql "$DATABASE_URL" -c "select category, is_anonymous, author_name, description from reports order by id"
psql "$DATABASE_URL" -c "select type, author_name, author_user_id is not null as con_cuenta, round(latitude::numeric,4) lat, round(longitude::numeric,4) lng from panic_alerts order by id"
test "$(psql "$DATABASE_URL" -Atc "select count(*) from reports where author_name like '%Juana%'")" = 0
test "$(psql "$DATABASE_URL" -Atc "select count(*) from panic_alerts where author_user_id is not null and abs(latitude + 11.1223) < 0.001")" = 2
