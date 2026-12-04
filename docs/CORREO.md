# Invitaciones, contraseña olvidada y correo

## Cómo funciona

- **Nadie puede registrarse solo.** Solo la administradora crea accesos, de dos formas (pantalla **Usuarios**):
  - **Invitar trabajador** (recomendado): escribe el nombre, el rol y, si lo tiene, el correo. El sistema da un
    enlace que se manda **por WhatsApp** (botón verde) o llega solo **por correo**. El trabajador lo abre, escoge su
    usuario y su contraseña, y entra con el rol que ella eligió. El enlace vence a los 7 días y sirve una sola vez.
    Las invitaciones sin usar aparecen en *Invitaciones pendientes* y se pueden cancelar.
  - **Crear yo mismo**: como antes, ella pone usuario y contraseña inicial.
- **¿Olvidó su contraseña?** (pantalla de inicio de sesión): el trabajador escribe su usuario o correo y le llega
  un enlace al correo (vence en 1 hora). Si no tiene correo, la administradora abre su usuario y pulsa
  **Enviarle un enlace para cambiar la contraseña**, y se lo manda por WhatsApp (vence en 24 horas).
  Poner una contraseña nueva también le quita el bloqueo por intentos fallidos.
- Todo lo demás del sistema sigue exigiendo sesión. La página le pide a Google y a otros buscadores que no la muestren
  (`robots.txt`, `X-Robots-Tag`).
- Seguridad: los enlaces son aleatorios (256 bits) y en la base solo queda su huella SHA-256. "¿Olvidó su contraseña?"
  responde lo mismo exista o no el usuario, y tiene límite de pedidos. Todo queda en la auditoría.

**Sin configurar correo el sistema funciona igual**: los enlaces se mandan por WhatsApp.

## Activar el envío por correo (Brevo, gratis hasta 300 correos al día)

Se usa la API de Brevo y no SMTP porque Railway bloquea SMTP en los planes Free y Hobby.

1. Crear una cuenta en <https://www.brevo.com> (plan *Free*) con el correo de la empresa.
2. **Remitente**: menú de la cuenta → *Senders, Domains & Dedicated IPs* → *Senders* → *Add a sender*.
   Escribir el nombre `PEGACER DEL LLANO` y el correo desde el que saldrán los mensajes; Brevo manda un código a ese
   correo para confirmarlo.
3. **Clave**: menú de la cuenta → *SMTP & API* → pestaña *API Keys* → *Generate a new API key*, nombre `pegacer`.
   Copiarla (empieza por `xkeysib-`); solo se muestra una vez.
4. En Railway, servicio del sistema → pestaña *Variables* → *New Variable*, una por una:

   | Variable | Valor |
   |---|---|
   | `APP_URL` | La dirección del sistema, sin `/` al final: `https://pegacer-del-llano-production.up.railway.app` (o el dominio propio cuando lo tengan) |
   | `BREVO_API_KEY` | La clave del paso 3 |
   | `CORREO_REMITENTE` | El correo verificado en el paso 2 |
   | `CORREO_REMITENTE_NOMBRE` | *(opcional)* Nombre que ve quien recibe. Por defecto `PEGACER DEL LLANO` |

   Ojo: si el navegador traduce la página de Railway, los nombres pueden salir en español. Escríbalos tal cual.
5. Railway vuelve a desplegar solo. En *Deploy Logs* debe aparecer `Correo activo: Brevo, remitente ...`.
   En **Usuarios → Invitar trabajador** deja de salir el aviso "El envío por correo no está activo".
6. Probar: invitarse a sí mismo con un correo personal, y revisar también la carpeta de spam.

Si falta cualquiera de `APP_URL`, `BREVO_API_KEY` o `CORREO_REMITENTE`, el correo queda apagado y todo se hace por WhatsApp.
Si Brevo rechaza un correo, el registro dice `Brevo no aceptó el correo ...` con el motivo.

**Sobre el spam**: con un remitente `@gmail.com` u `@hotmail.com` algunos correos pueden caer en spam. Cuando la
empresa tenga dominio propio, conviene verificarlo en Brevo (*Domains*, agrega unos registros DNS) y usar un
remitente como `sistema@sudominio.com`.

## SMS

No está incluido: en Colombia cada SMS tiene costo y requiere otro proveedor. El enlace por WhatsApp cubre a quien
no usa correo. Si más adelante se necesita, se puede agregar sin cambiar lo demás.
