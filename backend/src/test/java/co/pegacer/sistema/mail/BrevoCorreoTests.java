package co.pegacer.sistema.mail;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BrevoCorreoTests {
    @Test
    void sinLasTresVariablesNoEstaConfigurado() {
        assertThat(new BrevoCorreo("", "a@b.co", "X", "https://x").configurado()).isFalse();
        assertThat(new BrevoCorreo("k", "", "X", "https://x").configurado()).isFalse();
        assertThat(new BrevoCorreo("k", "a@b.co", "X", "").configurado()).isFalse();
        assertThat(new BrevoCorreo("k", "a@b.co", "X", "https://x").configurado()).isTrue();
        assertThat(new BrevoCorreo("", "", "X", "").enviar("a@b.co", "A", "s", "t")).isFalse();
    }

    @Test
    void elHtmlEscapaElTextoYEnlazaLasDirecciones() {
        String html = BrevoCorreo.html("Hola <Ana>:\nAbra https://p.co/#/invitacion/abc_-1\nGracias");
        assertThat(html).contains("Hola &lt;Ana&gt;:<br>")
                .contains("<a href=\"https://p.co/#/invitacion/abc_-1\">https://p.co/#/invitacion/abc_-1</a><br>Gracias");
    }
}
