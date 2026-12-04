package co.pegacer.sistema;

import co.pegacer.sistema.mail.Correo;
import co.pegacer.sistema.security.LoginAttempts;
import co.pegacer.sistema.service.AccesoService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Invitaciones, contraseña olvidada por correo y enlaces que la administradora manda por WhatsApp. */
@SpringBootTest(properties = "app.url-publica=https://pegacer.example/")
@AutoConfigureMockMvc
@ActiveProfiles({"demo", "test"})
@Import({TestDatabaseConfig.class, AccesoIntegrationTests.CorreoDePrueba.class})
@Transactional
class AccesoIntegrationTests {
    static final String PASSWORD = "Demo2026*";
    static final Pattern ENLACE = Pattern.compile("https://pegacer\\.example/#/(invitacion|restablecer)/([A-Za-z0-9_-]+)");

    record Enviado(String para, String asunto, String texto) { }

    /** Reemplaza a Brevo: guarda los correos en memoria. */
    @TestConfiguration
    static class CorreoDePrueba {
        @Bean @Primary
        Buzon buzon() { return new Buzon(); }
    }

    static class Buzon implements Correo {
        final List<Enviado> enviados = new ArrayList<>();
        boolean activo = true;
        @Override public boolean configurado() { return activo; }
        @Override public boolean enviar(String para, String nombre, String asunto, String texto) {
            if (!activo || para == null) return false;
            enviados.add(new Enviado(para, asunto, texto));
            return true;
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @Autowired LoginAttempts attempts;
    @Autowired AccesoService acceso;
    @Autowired Buzon buzon;

    @BeforeEach
    void limpiar() {
        attempts.reset();
        acceso.reiniciarLimites();
        buzon.enviados.clear();
        buzon.activo = true;
    }

    <T> T q(String sql, Class<T> type, Object... args) {
        em.flush();
        return jdbc.queryForObject(sql, type, args);
    }

    String token(String username, String password) throws Exception {
        String body = login(username, password).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/data/token").asText();
    }

    ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new java.util.HashMap<>(java.util.Map.of("username", username, "password", password)))));
    }

    MockHttpServletRequestBuilder as(String user, MockHttpServletRequestBuilder req) throws Exception {
        return req.header("Authorization", "Bearer " + token(user, PASSWORD)).contentType(MediaType.APPLICATION_JSON);
    }

    ResultActions publico(String path, String body) throws Exception {
        return mvc.perform(post("/api/public" + path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    JsonNode data(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("data");
    }

    static String tokenDe(String url) {
        Matcher m = ENLACE.matcher(url);
        assertThat(m.find()).as("enlace en: " + url).isTrue();
        return m.group(2);
    }

    @Test
    void laAdministradoraInvitaYElTrabajadorCreaSuUsuario() throws Exception {
        JsonNode inv = data(mvc.perform(as("admin", post("/api/invitations")).content("""
                {"fullName":"Luisa Gómez","email":"luisa@correo.com","role":"INVENTARIO"}"""))
                .andExpect(status().isCreated()));
        assertThat(inv.get("correoEnviado").asBoolean()).isTrue();
        String token = tokenDe(inv.get("url").asText());
        // El correo lleva el mismo enlace, y en la base no queda el enlace sino su huella
        assertThat(buzon.enviados).singleElement().satisfies(e -> {
            assertThat(e.para()).isEqualTo("luisa@correo.com");
            assertThat(e.texto()).contains(inv.get("url").asText()).contains("Inventario");
        });
        assertThat(q("SELECT count(*) FROM access_links WHERE token_hash = ?", Integer.class, token)).isZero();

        mvc.perform(as("admin", get("/api/invitations"))).andExpect(status().isOk())
           .andExpect(jsonPath("$.data.correoActivo").value(true))
           .andExpect(jsonPath("$.data.pendientes[0].fullName").value("Luisa Gómez"));

        publico("/invitations/info", "{\"token\":\"" + token + "\"}").andExpect(status().isOk())
           .andExpect(jsonPath("$.data.fullName").value("Luisa Gómez"))
           .andExpect(jsonPath("$.data.roleName").value("Inventario"));
        // Usuario ya existente: se pide otro
        publico("/invitations/accept", "{\"token\":\"" + token + "\",\"username\":\"admin\",\"password\":\"LuisaClave2026\"}")
           .andExpect(status().isConflict());
        publico("/invitations/accept", "{\"token\":\"" + token + "\",\"username\":\"LGomez\",\"password\":\"LuisaClave2026\"}")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.data.username").value("lgomez"))
           .andExpect(jsonPath("$.data.role").value("INVENTARIO"))
           .andExpect(jsonPath("$.data.email").value("luisa@correo.com"));
        login("lgomez", "LuisaClave2026").andExpect(status().isOk());
        assertThat(q("SELECT count(*) FROM audit_log WHERE action = 'ACEPTAR_INVITACION'", Integer.class)).isOne();

        // Sirve una sola vez y ya no aparece como pendiente
        publico("/invitations/accept", "{\"token\":\"" + token + "\",\"username\":\"otro\",\"password\":\"OtraClave2026\"}")
           .andExpect(status().isGone());
        mvc.perform(as("admin", get("/api/invitations"))).andExpect(jsonPath("$.data.pendientes.length()").value(0));
    }

    @Test
    void invitacionSinCorreoSeCompartePorWhatsappYSePuedeCancelar() throws Exception {
        JsonNode inv = data(mvc.perform(as("admin", post("/api/invitations")).content("""
                {"fullName":"Pedro Ruiz","role":"PRODUCCION"}""")).andExpect(status().isCreated()));
        assertThat(inv.get("correoEnviado").asBoolean()).isFalse();
        assertThat(buzon.enviados).isEmpty();
        String token = tokenDe(inv.get("url").asText());
        long id = q("SELECT id FROM access_links WHERE full_name = 'Pedro Ruiz'", Long.class);
        mvc.perform(as("admin", delete("/api/invitations/" + id))).andExpect(status().isOk());
        publico("/invitations/info", "{\"token\":\"" + token + "\"}").andExpect(status().isGone());
    }

    @Test
    void soloLaAdministradoraInvitaYGeneraEnlaces() throws Exception {
        mvc.perform(as("produccion", post("/api/invitations")).content("""
                {"fullName":"X","role":"ADMIN"}""")).andExpect(status().isForbidden());
        mvc.perform(as("gerencia", get("/api/invitations"))).andExpect(status().isForbidden());
        long id = q("SELECT id FROM users WHERE username = 'compras'", Long.class);
        mvc.perform(as("compras", post("/api/users/" + id + "/reset-link"))).andExpect(status().isForbidden());
        // Sin sesión tampoco
        mvc.perform(post("/api/invitations").contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void enlacesFalsosOVencidosNoSirven() throws Exception {
        publico("/invitations/info", "{\"token\":\"inventado\"}").andExpect(status().isGone());
        publico("/password/reset", "{\"token\":\"inventado\",\"password\":\"Clave2026xx\"}").andExpect(status().isGone());
        JsonNode inv = data(mvc.perform(as("admin", post("/api/invitations")).content("""
                {"fullName":"Vencida","role":"COMPRAS"}""")).andExpect(status().isCreated()));
        em.flush();
        jdbc.update("UPDATE access_links SET expires_at = now() - interval '1 minute' WHERE full_name = 'Vencida'");
        em.clear();
        publico("/invitations/info", "{\"token\":\"" + tokenDe(inv.get("url").asText()) + "\"}").andExpect(status().isGone());
    }

    @Test
    void olvideMiContrasenaPorCorreo() throws Exception {
        jdbc.update("UPDATE users SET email = 'compras@correo.com' WHERE username = 'compras'");
        publico("/password/forgot", "{\"usuarioOCorreo\":\"COMPRAS@correo.com\"}").andExpect(status().isOk())
           .andExpect(jsonPath("$.message").value(AccesoService.MENSAJE_OLVIDE));
        assertThat(buzon.enviados).singleElement().satisfies(e -> assertThat(e.para()).isEqualTo("compras@correo.com"));
        String token = tokenDe(buzon.enviados.get(0).texto());

        publico("/password/reset/info", "{\"token\":\"" + token + "\"}").andExpect(status().isOk())
           .andExpect(jsonPath("$.data.username").value("compras"));
        publico("/password/reset", "{\"token\":\"" + token + "\",\"password\":\"corta\"}").andExpect(status().isBadRequest());
        publico("/password/reset", "{\"token\":\"" + token + "\",\"password\":\"NuevaClave2026\"}").andExpect(status().isOk());
        login("compras", PASSWORD).andExpect(status().isUnauthorized());
        login("compras", "NuevaClave2026").andExpect(status().isOk());
        publico("/password/reset", "{\"token\":\"" + token + "\",\"password\":\"OtraVez2026xx\"}").andExpect(status().isGone());
        assertThat(q("SELECT count(*) FROM audit_log WHERE action = 'RESTABLECER_CONTRASENA'", Integer.class)).isOne();
    }

    @Test
    void olvideNoRevelaSiElUsuarioExiste() throws Exception {
        // Usuario sin correo, usuario inexistente y correo inexistente: misma respuesta, ningún correo
        jdbc.update("UPDATE users SET email = NULL WHERE username = 'produccion'");
        for (String dato : List.of("produccion", "noexiste", "nadie@correo.com")) {
            publico("/password/forgot", "{\"usuarioOCorreo\":\"" + dato + "\"}").andExpect(status().isOk())
               .andExpect(jsonPath("$.message").value(AccesoService.MENSAJE_OLVIDE));
        }
        assertThat(buzon.enviados).isEmpty();
    }

    @Test
    void olvideTieneLimiteDePedidos() throws Exception {
        jdbc.update("UPDATE users SET email = 'inv@correo.com' WHERE username = 'inventario'");
        for (int i = 0; i < 5; i++) publico("/password/forgot", "{\"usuarioOCorreo\":\"inventario\"}").andExpect(status().isOk());
        assertThat(buzon.enviados).hasSize(3);
        for (int i = 0; i < 5; i++) publico("/password/forgot", "{\"usuarioOCorreo\":\"x" + i + "\"}");
        publico("/password/forgot", "{\"usuarioOCorreo\":\"y\"}").andExpect(status().isTooManyRequests());
    }

    @Test
    void soloSirveElUltimoEnlaceDeRestablecer() throws Exception {
        long id = q("SELECT id FROM users WHERE username = 'gerencia'", Long.class);
        String primero = tokenDe(data(mvc.perform(as("admin", post("/api/users/" + id + "/reset-link"))).andExpect(status().isOk()))
                .get("url").asText());
        String segundo = tokenDe(data(mvc.perform(as("admin", post("/api/users/" + id + "/reset-link"))).andExpect(status().isOk()))
                .get("url").asText());
        publico("/password/reset/info", "{\"token\":\"" + primero + "\"}").andExpect(status().isGone());
        publico("/password/reset", "{\"token\":\"" + segundo + "\",\"password\":\"Gerencia2026x\"}").andExpect(status().isOk());
        login("gerencia", "Gerencia2026x").andExpect(status().isOk());
    }

    @Test
    void enlaceDeLaAdministradoraDesbloqueaElUsuario() throws Exception {
        jdbc.update("UPDATE users SET email = NULL WHERE username = 'inventario'");
        for (int i = 0; i < 5; i++) login("inventario", "mala");
        login("inventario", PASSWORD).andExpect(status().isTooManyRequests());
        long id = q("SELECT id FROM users WHERE username = 'inventario'", Long.class);
        JsonNode e = data(mvc.perform(as("admin", post("/api/users/" + id + "/reset-link"))).andExpect(status().isOk()));
        assertThat(e.get("correoEnviado").asBoolean()).isFalse(); // no tiene correo: se manda por WhatsApp
        publico("/password/reset", "{\"token\":\"" + tokenDe(e.get("url").asText()) + "\",\"password\":\"Inventario2026\"}")
           .andExpect(status().isOk());
        login("inventario", "Inventario2026").andExpect(status().isOk());
    }

    @Test
    void sinCorreoConfiguradoNoSeEnviaNada() throws Exception {
        buzon.activo = false;
        jdbc.update("UPDATE users SET email = 'compras@correo.com' WHERE username = 'compras'");
        publico("/password/forgot", "{\"usuarioOCorreo\":\"compras\"}").andExpect(status().isOk());
        assertThat(q("SELECT count(*) FROM access_links", Integer.class)).isZero();
        mvc.perform(as("admin", get("/api/invitations"))).andExpect(jsonPath("$.data.correoActivo").value(false));
    }

    @Test
    void elRestoDelApiSigueCerradoYNoSeIndexa() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/public/invitations/info")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
           .andExpect(header().string("X-Robots-Tag", "noindex, nofollow, noarchive"));
    }
}
