# Avisos en la app Android — configurar Firebase (una sola vez, gratis)

Sin esto la app funciona (mapa, reportes, botón de pánico), pero los teléfonos
no suenan con la app cerrada. El código ya está listo; faltan dos datos de tu
cuenta de Firebase.

## 1. Crear el proyecto y la app

1. Entra a <https://console.firebase.google.com> → **Agregar proyecto**.
2. Dentro del proyecto → **Agregar app** → **Android**.
3. **Nombre del paquete (exacto):** `pe.miradar.vecinal`
4. Descarga el archivo **`google-services.json`**. Los demás pasos de esa
   pantalla se pueden saltar.

## 2. Dárselo a la app (GitHub)

No subas el archivo al repositorio. En GitHub → repositorio → **Settings →
Secrets and variables → Actions → New repository secret**:

- Nombre: **`GOOGLE_SERVICES_JSON`**
- Valor: el contenido completo del archivo.

## 3. Darle permiso de envío al servidor (Render)

En Firebase: **Configuración del proyecto → Cuentas de servicio → Generar nueva
clave privada**. En Render, agrega la variable de entorno:

- **`FCM_SERVICE_ACCOUNT`** = el contenido completo de ese otro archivo.

Es una clave privada: no la compartas ni la subas a GitHub.

## 4. Compilar y probar

1. GitHub → **Actions → 📱 Build Android APK → Run workflow** → elige la rama.
2. Descarga **radar-vecinal-apk**, descomprímelo e instala `radar-vecinal.apk`.
3. Necesitas **dos teléfonos** a menos de 1 km. En ambos abre la app, acepta la
   ubicación y las notificaciones.
4. En uno, inicia sesión y manda una alerta de prueba (avisa antes a serenazgo).
   En el otro, con la app cerrada, debe sonar.

## Cómo funciona

- El mapa está dividido en zonas de ~1.1 km. El teléfono se suscribe solo a la
  zona donde se abrió la app por última vez y, si el vecino la guarda, a la de
  su casa. **El servidor no recibe ni guarda esa ubicación.**
- El servidor avisa a las zonas que toca el radio (1 o 2 km) y cada teléfono
  mide su distancia exacta antes de sonar.
- Límite: si el vecino se muda de zona sin abrir la app, sigue recibiendo los
  avisos de la anterior.
