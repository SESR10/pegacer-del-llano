import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { LuArrowLeft, LuCheck, LuKeyRound, LuMail, LuUserPlus } from 'react-icons/lu';
import { apiFetch, apiFetchFull, useAuth } from '../services/auth';

/**
 * Pantallas sin sesión: aceptar una invitación, "¿Olvidó su contraseña?" y crear una contraseña nueva con el enlace.
 * El enlace llega en la dirección (#/invitacion/<código>) y se manda al servidor en el cuerpo de la petición.
 */

/** Ruta pública según la dirección, o null si es una pantalla normal. */
export function rutaPublica(hash: string): { tipo: 'invitacion' | 'restablecer'; token: string } | { tipo: 'olvide' } | null {
  const m = /^#\/(invitacion|restablecer)\/([A-Za-z0-9_-]+)/.exec(hash);
  if (m) return { tipo: m[1] as 'invitacion' | 'restablecer', token: m[2] };
  if (hash.startsWith('#/olvide')) return { tipo: 'olvide' };
  return null;
}

function irAlInicio() { window.location.hash = '#/'; }

function Marco({ title, lead, children }: { title: ReactNode; lead?: ReactNode; children: ReactNode }) {
  return (
    <div className="login-screen">
      <div>
        <div className="login-card">
          <div className="brand">
            <div className="brand-logo">P</div>
            <div>
              <div className="brand-name">PEGACER DEL LLANO</div>
              <div className="brand-sub">Sistema Integral de Producción</div>
            </div>
          </div>
          <div className="hazard" />
          <div className="login-body">
            <h2>{title}</h2>
            {lead && <p className="lead">{lead}</p>}
            {children}
          </div>
        </div>
        <div className="login-foot">
          <a className="login-legal" href="#/privacidad">Política de tratamiento de datos personales</a>
        </div>
      </div>
    </div>
  );
}

function Volver() {
  return <button type="button" className="btn" onClick={irAlInicio}><LuArrowLeft /> Volver a iniciar sesión</button>;
}

/** Contraseña con confirmación: evita que alguien quede por fuera por un error al escribir. */
function CamposContrasena({ password, setPassword, repeat, setRepeat }: { password: string; setPassword: (v: string) => void; repeat: string; setRepeat: (v: string) => void }) {
  return (
    <>
      <label className="field">
        <span>Contraseña nueva <em>(mínimo 8 caracteres)</em></span>
        <input type="password" autoComplete="new-password" maxLength={72} value={password} onChange={(e) => setPassword(e.target.value)} />
      </label>
      <label className="field">
        <span>Repita la contraseña</span>
        <input type="password" autoComplete="new-password" maxLength={72} value={repeat} onChange={(e) => setRepeat(e.target.value)} />
      </label>
    </>
  );
}

function validarContrasena(password: string, repeat: string): string | null {
  if (password.length < 8 || password.length > 72) return 'La contraseña debe tener entre 8 y 72 caracteres.';
  if (password !== repeat) return 'Las dos contraseñas no coinciden.';
  return null;
}

interface InvitacionInfo { fullName: string; email: string | null; roleName: string; expiresAt: string }

export function AceptarInvitacion({ token }: { token: string }) {
  const { login } = useAuth();
  const [info, setInfo] = useState<InvitacionInfo | null>(null);
  const [linkError, setLinkError] = useState<string | null>(null);
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    apiFetch<InvitacionInfo>('/api/public/invitations/info', { method: 'POST', body: JSON.stringify({ token }) })
      .then((i) => { setInfo(i); setEmail(i.email ?? ''); })
      .catch((e) => setLinkError((e as Error).message));
  }, [token]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    const user = username.trim();
    if (!/^[a-zA-Z0-9._-]{3,50}$/.test(user)) return setError('El usuario debe tener entre 3 y 50 letras o números, sin espacios (puede usar punto, guion o guion bajo).');
    if (email.trim() && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())) return setError('El correo no es válido.');
    const bad = validarContrasena(password, repeat);
    if (bad) return setError(bad);
    setBusy(true);
    try {
      const created = await apiFetch<{ username: string }>('/api/public/invitations/accept', {
        method: 'POST', body: JSON.stringify({ token, username: user, email: email.trim() || null, password }),
      });
      irAlInicio();
      await login(created.username, password);
    } catch (err) {
      setError((err as Error).message);
      setBusy(false);
    }
  }

  if (linkError) return <Marco title="Invitación no válida" lead={linkError}><Volver /></Marco>;
  if (!info) return <Marco title="Invitación"><p className="muted">Revisando la invitación…</p></Marco>;

  return (
    <Marco title={<><LuUserPlus /> Bienvenido, {info.fullName}</>}
      lead={<>La administradora lo invitó con el rol <strong>{info.roleName}</strong>. Escoja el usuario y la contraseña con los que va a entrar.</>}>
      <form className="form" onSubmit={submit} noValidate style={{ display: 'grid', gap: 16 }}>
        <label className="field">
          <span>Usuario <em>(sin espacios, ej: jperez)</em></span>
          <input autoFocus autoComplete="username" autoCapitalize="none" maxLength={50} value={username} onChange={(e) => setUsername(e.target.value)} />
        </label>
        <label className="field">
          <span>Correo <em>(opcional, sirve para recuperar la contraseña)</em></span>
          <input type="email" autoComplete="email" maxLength={120} value={email} onChange={(e) => setEmail(e.target.value)} />
        </label>
        <CamposContrasena password={password} setPassword={setPassword} repeat={repeat} setRepeat={setRepeat} />
        {error && <div className="form-error" role="alert">{error}</div>}
        <button className="btn-primary" type="submit" disabled={busy}><LuCheck /> {busy ? 'Creando…' : 'Crear mi usuario y entrar'}</button>
      </form>
    </Marco>
  );
}

export function OlvideContrasena() {
  const [dato, setDato] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!dato.trim()) return setError('Escriba su usuario o su correo.');
    setBusy(true);
    try {
      const r = await apiFetchFull<null>('/api/public/password/forgot', { method: 'POST', body: JSON.stringify({ usuarioOCorreo: dato.trim() }) });
      setDone(r.message);
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  if (done) return <Marco title={<><LuMail /> Revise su correo</>} lead={done}><Volver /></Marco>;
  return (
    <Marco title="¿Olvidó su contraseña?" lead="Escriba su usuario o el correo que tiene registrado. Le enviamos un enlace para crear una contraseña nueva.">
      <form className="form" onSubmit={submit} noValidate style={{ display: 'grid', gap: 16 }}>
        <label className="field">
          <span>Usuario o correo</span>
          <input autoFocus autoCapitalize="none" autoComplete="username" maxLength={120} value={dato} onChange={(e) => setDato(e.target.value)} />
        </label>
        {error && <div className="form-error" role="alert">{error}</div>}
        <button className="btn-primary" type="submit" disabled={busy}><LuMail /> {busy ? 'Enviando…' : 'Enviarme el enlace'}</button>
        <p className="muted small m0">¿No tiene correo registrado? Pídale a la administradora un enlace por WhatsApp.</p>
        <Volver />
      </form>
    </Marco>
  );
}

export function RestablecerContrasena({ token }: { token: string }) {
  const { login } = useAuth();
  const [info, setInfo] = useState<{ fullName: string; username: string } | null>(null);
  const [linkError, setLinkError] = useState<string | null>(null);
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    apiFetch<{ fullName: string; username: string }>('/api/public/password/reset/info', { method: 'POST', body: JSON.stringify({ token }) })
      .then(setInfo)
      .catch((e) => setLinkError((e as Error).message));
  }, [token]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    const bad = validarContrasena(password, repeat);
    if (bad) return setError(bad);
    setBusy(true);
    try {
      await apiFetch('/api/public/password/reset', { method: 'POST', body: JSON.stringify({ token, password }) });
      irAlInicio();
      await login(info!.username, password);
    } catch (err) {
      setError((err as Error).message);
      setBusy(false);
    }
  }

  if (linkError) return <Marco title="Enlace no válido" lead={linkError}><Volver /></Marco>;
  if (!info) return <Marco title="Contraseña nueva"><p className="muted">Revisando el enlace…</p></Marco>;
  return (
    <Marco title={<><LuKeyRound /> Contraseña nueva</>} lead={<>Hola, {info.fullName}. Su usuario es <strong className="mono">{info.username}</strong>.</>}>
      <form className="form" onSubmit={submit} noValidate style={{ display: 'grid', gap: 16 }}>
        <CamposContrasena password={password} setPassword={setPassword} repeat={repeat} setRepeat={setRepeat} />
        {error && <div className="form-error" role="alert">{error}</div>}
        <button className="btn-primary" type="submit" disabled={busy}><LuCheck /> {busy ? 'Guardando…' : 'Guardar y entrar'}</button>
      </form>
    </Marco>
  );
}
