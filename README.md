# Observatorio Lara
Aplicación Android nativa con dashboard climático y cambiario de Barquisimeto, Venezuela.

## V2.6
- Corrige los botones Activar/Inactivar mediante confirmación dentro de la pantalla, sin depender de diálogos JavaScript del WebView. Actualiza el estado confirmado por Supabase y evita solicitudes simultáneas.

## V2.5
- Calendario completo del mercado BCV/EUR con fecha valor oficial y registros de referencia separados para fines de semana y feriados (política del siguiente día hábil publicado; si no se conoce, última oficial). Conserva cotizaciones oficiales y referencias identificadas en historial/Excel.
- Binance diario usa cierres históricos verificados o última observación horaria real (referencia parcial durante el día), nunca reconstruye horas faltantes. Cron BCV desde 17:00 Caracas todos los días; comprobaciones posteriores.

## V2.4
- Acceso a Ajustes mediante Supabase Auth (usuario y contraseña); sesión cifrada en Android Keystore con límite absoluto de 24 horas desde la sesión Auth, verificación al reconectar y periódica en primer plano; al inactivar usuarios se revocan sus sesiones y se bloquea su autenticación. La función observatorio-accounts valida el JWT y app_metadata en el servidor. Únicamente admin puede crear/listar usuarios; el rol se asigna exclusivamente en el servidor. Las claves administrativas nunca se incluyen en el APK ni en Git.

## V2.3
- Inicio simplificado: conserva el clima actual y cuatro indicadores; retira el pronóstico visible.
- Ajustes compactos: conserva alertas y versión instalada, sin bloques informativos ni controles manuales de actualización salvo autorización necesaria. Sincronización, registros, widgets e instalación automática se mantienen.

## V2.2
- Descarga automática activada por defecto y auto-instalación mediante PackageInstaller en Android 12+ cuando está autorizada; mantiene confirmación como alternativa si Android la requiere.
- Sincronización horaria persistente (también sin widgets), trabajo pendiente con requisito de red y reintentos tras fallos; recuperación al reconectar también en la pantalla abierta.

## V2.1
- Icono corporativo renovado; clima principal y cuadrícula adaptable de cuatro tarjetas (USD BCV, EUR BCV, USDT P2P, brecha). Los detalles se despliegan al tocar cada tarjeta; pronóstico debajo.

## V2.0
- Identidad corporativa, pronóstico de 7 días (Supabase / Open-Meteo), 2 widgets de Android.
- Comparación anual interactiva; exportación real XLSX mensual y anual mediante el selector de archivos de Android.
- Alertas configurables por tasa y porcentaje. Consultas en segundo plano sujetas a restricciones de Android.
- Actualizador de GitHub Releases: consulta el último tag semántico, descarga el APK público, valida tamaño/hash cuando está disponible, paquete, incremento de versionCode y certificado idéntico. En v2.0 la instalación requiere confirmación del usuario.

## Compilación
SDK Android 35 / Build Tools 35.0.0, ECJ 3.38.0, JDK 17+, zip y la clave privada original.
Define ANDROID_HOME, ECJ_JAR, LARA_KEYSTORE, LARA_STOREPASS y LARA_KEYPASS en un entorno privado; ejecuta ./build.sh. Nunca publiques la clave de firma o contraseña. El APK de este proyecto continúa usando el mismo identificador y certificado de V1.0.

## Compilación automática (GitHub Actions)
La automatización `build-release.yml` prepara Android SDK 35, ECJ y JDK 17; ejecuta las pruebas y comprueba que la versión y el certificado de firma coincidan con la línea original antes de publicar un APK. Solo se ejecuta en `main` y no reemplaza releases existentes.

Configura estos secretos de Actions en los ajustes del repositorio, nunca en el código:
- `LARA_KEYSTORE_BASE64`: almacén de firma original codificado en base64.
- `LARA_STOREPASS`: contraseña del almacén original.
- `LARA_KEYPASS`: contraseña de la clave del alias `lara`.

El certificado esperado se ha fijado a partir del APK v2.5. Si los secretos no existen o la firma difiere, el flujo se detiene sin publicar. Después de configurarlos, inicia manualmente el workflow desde Actions para la versión pendiente o incrementa versionName y versionCode y actualiza la interfaz en una nueva revisión de main. La tarea anterior de publicación de APK precompilado queda disponible como alternativa; no iniciar ambos flujos a la vez.

## Releases
Repositorio previsto: https://github.com/unluiscampos/observatorio-lara . Debe ser público para que el actualizador lea releases sin autenticación.
1. Incrementa versionCode y versionName en AndroidManifest.xml.
2. Compila y firma con la clave original.
3. Commit de dist/Observatorio_Lara_vX.Y.apk y dist/version.txt en main. El workflow publica el APK firmado, con el tag vX.Y; no recompila ni expone claves.
4. Si GitHub Actions no está habilitado, crea la release manualmente y adjunta exactamente el APK firmado.
Android solicita autorización de instalación desde este origen. En v2.2 se solicita instalación sin interacción mediante la API oficial, sujeta al permiso de origen y condiciones de Android; puede requerir confirmación. La búsqueda se ejecuta al abrir la app; la descarga automática opcional también programa comprobaciones de fondo.

## Supabase
El proyecto conectado tiene tareas Cron activas y tablas de observaciones/pronóstico. La clave del cliente embebida es publishable, de solo lectura bajo RLS. La función Edge valida la clave de Cron de 64 caracteres hexadecimales contra Vault mediante una RPC ejecutable únicamente por service_role. Configurar observatorio_cron_key en Vault para Cron, **jamás** en Git. No sustituir la función activa sin configurar ese secreto. Las migraciones sirven para restauración en un proyecto nuevo; en el proyecto actual ya fueron aplicadas.

Fuentes: Monitor Dólar Venezuela (tasas BCV/euro y Binance P2P referenciales; histórico de Binance disponible desde septiembre 2026); Open-Meteo (clima y pronóstico). Las estadísticas muestran variación cambiaria, no inflación oficial. Cotizaciones y pronósticos son informativos.
