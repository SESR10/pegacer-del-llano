-- Enlaces de un solo uso:
--  * INVITACION: la administradora invita a un trabajador con un rol; él crea su usuario y contraseña.
--  * RESTABLECER: enlace para poner una contraseña nueva (pedido por correo o generado por la administradora).
-- Solo se guarda el SHA-256 del enlace: quien lea la base no puede usar los enlaces pendientes.
CREATE TABLE access_links (
    id            BIGSERIAL PRIMARY KEY,
    purpose       VARCHAR(20)  NOT NULL CHECK (purpose IN ('INVITACION', 'RESTABLECER')),
    token_hash    VARCHAR(64)  NOT NULL UNIQUE,
    user_id       BIGINT       REFERENCES users (id),
    full_name     VARCHAR(120),
    email         VARCHAR(120),
    role_id       SMALLINT     REFERENCES roles (id),
    created_by    BIGINT       REFERENCES users (id),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at    TIMESTAMPTZ  NOT NULL,
    used_at       TIMESTAMPTZ,
    cancelled_at  TIMESTAMPTZ,
    CHECK (purpose <> 'RESTABLECER' OR user_id IS NOT NULL),
    CHECK (purpose <> 'INVITACION' OR (full_name IS NOT NULL AND role_id IS NOT NULL))
);
CREATE INDEX idx_access_links_user ON access_links (user_id);
