# Nest Web (PWA) · Despliegue gratuito en Firebase

## 1. Probar en local (sin Firebase)
```bash
cd web
npm install
npm run dev
```
Sin `.env`, la app funciona en modo local del navegador (`localStorage`) y es compatible con las copias `.json` (`v4`) de Nest Android.

## 2. Conectar a un proyecto Firebase gratuito (plan Spark, 0 €)
1. En [Firebase Console](https://console.firebase.google.com/), crea un proyecto nuevo (por ejemplo `nest-cuentas`) en plan **Spark**.
2. Activa **Authentication** → *Sign-in method*: **Google** y/o **Correo electrónico y contraseña**.
3. Activa **Firestore Database** en modo producción (se usarán las reglas de `firestore.rules`, donde cada usuario solo accede a sus propios datos).
4. En **Configuración del proyecto → Tus apps → Web (`</>` )**, registra la app y copia las credenciales a `web/.env` (partiendo de `web/.env.example`):
   ```env
   VITE_FIREBASE_API_KEY=...
   VITE_FIREBASE_AUTH_DOMAIN=...
   VITE_FIREBASE_PROJECT_ID=...
   VITE_FIREBASE_APP_ID=...
   ```
5. Compila y despliega gratis en Firebase Hosting:
   ```bash
   npm run build
   firebase use --add   # elige el nuevo proyecto nest-cuentas
   firebase deploy
   ```

## 3. Conectar la app Android (mismos datos en tiempo real)
1. En el mismo proyecto de Firebase, ve a **Configuración del proyecto → Tus apps → Añadir app → Android**.
2. Usa como nombre de paquete: `com.cuentascasa.app`.
3. Descarga `google-services.json` y cópialo en `app/google-services.json` (el archivo `.gitignore` puede ignorarlo si no quieres subirlo a git).
4. Recompila la app Android en Android Studio e inicia sesión en **Ajustes → Cuenta y sincronización** con la misma cuenta de correo/contraseña que en la Web.

## 4. Instalar en iPhone / iPad / Android (Web PWA)
- Abre la URL `https://<tu-proyecto>.web.app` en **Safari** (iPhone/iPad) o **Chrome** (Android).
- Pulsa **Compartir → Añadir a pantalla de inicio** (iOS) o **Instalar app** (Android).
