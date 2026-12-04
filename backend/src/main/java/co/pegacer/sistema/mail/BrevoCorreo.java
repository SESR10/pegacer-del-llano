package co.pegacer.sistema.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.util.List;
import java.util.Map;

/**
 * Correo por la API HTTP de Brevo (https://www.brevo.com, plan gratis de 300 correos al día).
 * Se usa la API y no SMTP porque Railway bloquea la salida por SMTP en los planes Free y Hobby.
 * Variables: BREVO_API_KEY, CORREO_REMITENTE (correo verificado en Brevo) y APP_URL.
 */
@Component
public class BrevoCorreo implements Correo {
    private static final Logger log = LoggerFactory.getLogger(BrevoCorreo.class);
    static final String API = "https://api.brevo.com/v3/smtp/email";

    private final String apiKey;
    private final String remitente;
    private final String remitenteNombre;
    private final String urlPublica;
    private final RestClient http;

    public BrevoCorreo(@Value("${app.correo.brevo-api-key:}") String apiKey,
                       @Value("${app.correo.remitente:}") String remitente,
                       @Value("${app.correo.remitente-nombre:PEGACER DEL LLANO}") String remitenteNombre,
                       @Value("${app.url-publica:}") String urlPublica) {
        this.apiKey = apiKey.trim();
        this.remitente = remitente.trim();
        this.remitenteNombre = remitenteNombre.trim();
        this.urlPublica = urlPublica.trim();
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5_000);
        f.setReadTimeout(10_000);
        this.http = RestClient.builder().requestFactory(f).build();
        if (configurado()) log.info("Correo activo: Brevo, remitente {}.", this.remitente);
        else log.info("Correo sin configurar (BREVO_API_KEY, CORREO_REMITENTE o APP_URL vacías): los enlaces se comparten a mano.");
    }

    /** Texto a HTML: escapa todo y convierte las direcciones https://... en enlaces. */
    static String html(String texto) {
        return HtmlUtils.htmlEscape(texto)
                .replaceAll("(https?://[^\\s<]+)", "<a href=\"$1\">$1</a>")
                .replace("\n", "<br>");
    }

    @Override
    public boolean configurado() { return !apiKey.isEmpty() && !remitente.isEmpty() && !urlPublica.isEmpty(); }

    @Override
    public boolean enviar(String para, String nombre, String asunto, String texto) {
        if (!configurado() || para == null || para.isBlank()) return false;
        Map<String, Object> body = Map.of(
                "sender", Map.of("name", remitenteNombre, "email", remitente),
                "to", List.of(Map.of("email", para, "name", nombre == null || nombre.isBlank() ? para : nombre)),
                "subject", asunto,
                "textContent", texto,
                "htmlContent", "<div style=\"font-family:Arial,sans-serif;font-size:15px;line-height:1.5\">"
                        + html(texto) + "</div>");
        try {
            http.post().uri(API)
                .header("api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
            log.info("Correo \"{}\" enviado.", asunto);
            return true;
        } catch (Exception e) {
            // No se registra la dirección ni el enlace: solo el motivo.
            log.warn("Brevo no aceptó el correo \"{}\": {}", asunto, e.getMessage());
            return false;
        }
    }
}
