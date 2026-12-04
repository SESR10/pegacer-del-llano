import { useCallback, useEffect, useState, type FormEvent, useLayoutEffect } from 'react';
import { LuCheck, LuCopy, LuKeyRound, LuMessageCircle, LuPencil, LuPlus, LuUserPlus, LuX } from 'react-icons/lu';
import { apiFetch, useAuth } from '../services/auth';
import { DEMO_ONLY } from '../services/data';
import { Card, Chip, Modal, PageHead, Segmented, Spinner, Table, useToast, type Column } from '../components/ui';

export interface AppUser { id: number; username: string; fullName: string; email: string | null; role: string; roleName: string; active: boolean }

export const ROLES: { code: string; name: string; can: string }[] = [
  { code: 'ADMIN', name: 'Administrador', can: 'Todo, incluidos usuarios, configuración y auditoría.' },
  { code: 'PRODUCCION', name: 'Producción', can: 'Cochadas, fórmulas, despachos y desperdicios.' },
  { code: 'INVENTARIO', name: 'Inventario', can: 'Productos, ajustes, despachos y desperdicios.' },
  { code: 'COMPRAS', name: 'Compras', can: 'Proveedores y compras.' },
  { code: 'GERENCIA', name: 'Gerencia', can: 'Solo consulta y reportes.' },
];

/** Demostración sin servidor: usuarios DEMO en memoria (se pierden al recargar). */
let demoUsers: AppUser[] = [
  { id: 1, username: 'admin', fullName: 'Administrador DEMO', email: null, role: 'ADMIN', roleName: 'Administrador', active: true },
  { id: 2, username: 'produccion', fullName: 'Jefe de Producción DEMO', email: null, role: 'PRODUCCION', roleName: 'Producción', active: true },
  { id: 3, username: 'inventario', fullName: 'Auxiliar de Inventario DEMO', email: null, role: 'INVENTARIO', roleName: 'Inventario', active: true },
  { id: 4, username: 'compras', fullName: 'Compras DEMO', email: null, role: 'COMPRAS', roleName: 'Compras', active: true },
  { id: 5, username: 'gerencia', fullName: 'Gerencia DEMO', email: null, role: 'GERENCIA', roleName: 'Gerencia', active: true },
];

/** Enlace de un solo uso (invitación o contraseña nueva) recién creado. */
export interface Enlace { url: string; expiresAt: string; correoEnviado: boolean; fullName: string }
interface Invitacion { id: number; fullName: string; email: string | null; role: string; roleName: string; createdAt: string; expiresAt: string }

let demoInvitaciones: Invitacion[] = [];

/** Usuarios (Fase 15): solo el Administrador crea, edita, desactiva y cambia contraseñas. */
export default function UsuariosPage() {
  const { user } = useAuth();
  const toast = useToast();
  const isAdmin = DEMO_ONLY || user?.role === 'ADMIN';
  const [users, setUsers] = useState<AppUser[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [editing, setEditing] = useState<AppUser | null | undefined>(undefined);
  const [inviting, setInviting] = useState(false);
  const [invitaciones, setInvitaciones] = useState<{ correoActivo: boolean; pendientes: Invitacion[] } | null>(null);

  const load = useCallback(async () => {
    if (DEMO_ONLY) { setUsers([...demoUsers]); setInvitaciones({ correoActivo: false, pendientes: [...demoInvitaciones] }); return; }
    try {
      const [u, i] = await Promise.all([
        apiFetch<AppUser[]>('/api/users'),
        apiFetch<{ correoActivo: boolean; pendientes: Invitacion[] }>('/api/invitations'),
      ]);
      setUsers(u);
      setInvitaciones(i);
    } catch (e) { setError((e as Error).message); }
  }, []);

  async function cancelar(inv: Invitacion) {
    if (!window.confirm(`¿Cancelar la invitación de ${inv.fullName}? El enlace dejará de servir.`)) return;
    try {
      if (DEMO_ONLY) demoInvitaciones = demoInvitaciones.filter((x) => x.id !== inv.id);
      else await apiFetch(`/api/invitations/${inv.id}`, { method: 'DELETE' });
      toast(`Invitación de ${inv.fullName} cancelada.`);
      await load();
    } catch (e) { setError((e as Error).message); }
  }
  useEffect(() => { if (isAdmin) load(); }, [isAdmin, load]);

  if (!isAdmin) {
    return (
      <>
        <PageHead title="Usuarios" subtitle="Cuentas de acceso y roles." />
        <div className="notice">Solo el Administrador puede ver y cambiar los usuarios.</div>
        <RolesCard />
      </>
    );
  }

  const columns: Column<AppUser>[] = [
    { key: 'name', label: 'Nombre', primary: true, render: (u) => <span className="strong">{u.fullName} {u.id === user?.id && <span className="muted small">(usted)</span>}</span> },
    { key: 'username', label: 'Usuario', render: (u) => <span className="mono">{u.username}</span> },
    { key: 'role', label: 'Rol', render: (u) => u.roleName },
    { key: 'email', label: 'Correo', hideSm: true, render: (u) => u.email ?? '—' },
    { key: 'active', label: 'Estado', render: (u) => <Chip tone={u.active ? 'ok' : 'neutral'}>{u.active ? 'Activo' : 'Inactivo'}</Chip> },
    { key: 'edit', label: '', width: 48, action: true, render: (u) => (
      <button type="button" className="icon-btn sm" aria-label={`Editar ${u.fullName}`} title="Editar" onClick={(e) => { e.stopPropagation(); setEditing(u); }}><LuPencil /></button>
    ) },
  ];

  return (
    <>
      <PageHead title="Usuarios" subtitle="Cuentas de acceso y roles. Un usuario inactivo no puede iniciar sesión, pero su historial se conserva."
        actions={<>
          <button type="button" className="btn" onClick={() => setEditing(null)}><LuPlus /> Crear yo mismo</button>
          <button type="button" className="btn-primary" onClick={() => setInviting(true)}><LuUserPlus /> Invitar trabajador</button>
        </>} />
      {DEMO_ONLY && <div className="notice">En la demostración los cambios no se guardan.</div>}
      {error && <div className="form-error">{error}</div>}
      <Card flush className={DEMO_ONLY ? 'mt' : ''}>
        {users ? <Table columns={columns} rows={users} rowKey={(u) => u.id} empty="No hay usuarios." onRowClick={(u) => setEditing(u)} /> : <Spinner label="Cargando usuarios…" />}
      </Card>
      {invitaciones && invitaciones.pendientes.length > 0 && (
        <Card className="mt" title="Invitaciones pendientes" extra={<span className="muted small">Vencen a los 7 días</span>}>
          {invitaciones.pendientes.map((inv) => (
            <div key={inv.id} className="invite-row">
              <div>
                <strong>{inv.fullName}</strong> <span className="muted small">· {inv.roleName}{inv.email ? ` · ${inv.email}` : ''}</span>
                <div className="muted small">Vence el {new Date(inv.expiresAt).toLocaleDateString('es-CO', { day: 'numeric', month: 'long' })}</div>
              </div>
              <button type="button" className="btn" onClick={() => cancelar(inv)}><LuX /> Cancelar</button>
            </div>
          ))}
        </Card>
      )}
      <RolesCard />
      <InvitarForm open={inviting} correoActivo={invitaciones?.correoActivo ?? false} onClose={() => setInviting(false)} onSaved={load} />
      <UserForm open={editing !== undefined} target={editing ?? null} selfId={user?.id} onClose={() => setEditing(undefined)}
        onSaved={async (msg) => { toast(msg); await load(); }} />
    </>
  );
}

function RolesCard() {
  return (
    <Card className="mt" title="Qué puede hacer cada rol" extra={<span className="muted small">Todos pueden consultar</span>}>
      <div className="roles-grid">
        {ROLES.map((r) => <div key={r.code} className="role-item"><strong>{r.name}</strong><span className="muted small">{r.can}</span></div>)}
      </div>
    </Card>
  );
}

function UserForm({ open, target, selfId, onClose, onSaved }: { open: boolean; target: AppUser | null; selfId?: number; onClose: () => void; onSaved: (msg: string) => Promise<void> }) {
  const [username, setUsername] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState('PRODUCCION');
  const [active, setActive] = useState<'SI' | 'NO'>('SI');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [enlace, setEnlace] = useState<Enlace | null>(null);
  const self = target?.id === selfId;

  async function crearEnlace() {
    if (!target) return;
    setError(null);
    setBusy(true);
    try {
      setEnlace(DEMO_ONLY ? enlaceDemo('restablecer', target.fullName)
        : await apiFetch<Enlace>(`/api/users/${target.id}/reset-link`, { method: 'POST' }));
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  // useLayoutEffect: el formulario se limpia antes de mostrarse, así no se borra lo que se alcance a escribir.
  useLayoutEffect(() => {
    if (!open) return;
    setUsername(target?.username ?? ''); setFullName(target?.fullName ?? ''); setEmail(target?.email ?? '');
    setRole(target?.role ?? 'PRODUCCION'); setActive(target?.active === false ? 'NO' : 'SI'); setPassword(''); setError(null); setEnlace(null);
  }, [open, target]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!target && !/^[a-zA-Z0-9._-]{3,50}$/.test(username.trim())) return setError('El usuario debe tener entre 3 y 50 letras, números, punto, guion o guion bajo.');
    if (!fullName.trim()) return setError('El nombre completo es obligatorio.');
    if (email.trim() && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())) return setError('El correo no es válido.');
    if ((!target || password) && (password.length < 8 || password.length > 72)) return setError('La contraseña debe tener entre 8 y 72 caracteres.');
    setBusy(true);
    try {
      const body = { fullName: fullName.trim(), email: email.trim() || null, role, active: active === 'SI', password: password || null };
      if (DEMO_ONLY) {
        const roleName = ROLES.find((r) => r.code === role)!.name;
        if (target) demoUsers = demoUsers.map((u) => (u.id === target.id ? { ...u, ...body, roleName } : u));
        else {
          if (demoUsers.some((u) => u.username.toLowerCase() === username.trim().toLowerCase())) throw new Error(`Ya existe el usuario ${username.trim()}.`);
          demoUsers = [...demoUsers, { id: Math.max(...demoUsers.map((u) => u.id)) + 1, username: username.trim(), ...body, roleName }];
        }
      } else if (target) {
        await apiFetch(`/api/users/${target.id}`, { method: 'PUT', body: JSON.stringify(body) });
      } else {
        await apiFetch('/api/users', { method: 'POST', body: JSON.stringify({ username: username.trim(), fullName: body.fullName, email: body.email, role, password }) });
      }
      await onSaved(target ? `Usuario ${fullName.trim()} actualizado.` : `Usuario ${username.trim()} creado.`);
      onClose();
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  const footer = (
    <>
      <button type="button" className="btn" onClick={onClose} disabled={busy}>Cancelar</button>
      <button type="submit" form="user-form" className="btn-primary" disabled={busy}><LuCheck /> {busy ? 'Guardando…' : target ? 'Guardar cambios' : 'Crear usuario'}</button>
    </>
  );

  return (
    <Modal open={open} title={target ? 'Editar usuario' : 'Nuevo usuario'} onClose={onClose} footer={footer}>
      <form id="user-form" className="form" onSubmit={submit} noValidate>
        <div className="form-grid two-cols">
          <label className="field">
            <span>Usuario</span>
            <input value={username} disabled={!!target} maxLength={50} autoComplete="off" onChange={(e) => setUsername(e.target.value)} placeholder="jperez" />
          </label>
          <label className="field">
            <span>Nombre completo</span>
            <input value={fullName} maxLength={120} onChange={(e) => setFullName(e.target.value)} placeholder="Juan Pérez" />
          </label>
          <label className="field">
            <span>Correo <em>(opcional)</em></span>
            <input type="email" value={email} maxLength={120} onChange={(e) => setEmail(e.target.value)} placeholder="juan@empresa.com" />
          </label>
          <label className="field">
            <span>Rol</span>
            <select value={role} disabled={self && target?.role === 'ADMIN'} onChange={(e) => setRole(e.target.value)}>
              {ROLES.map((r) => <option key={r.code} value={r.code}>{r.name}</option>)}
            </select>
          </label>
        </div>
        <p className="muted small m0">{ROLES.find((r) => r.code === role)?.can}</p>
        <label className="field">
          <span>{target ? <>Nueva contraseña <em>(déjela vacía para no cambiarla)</em></> : 'Contraseña inicial'}</span>
          <input type="password" value={password} maxLength={72} autoComplete="new-password" onChange={(e) => setPassword(e.target.value)} placeholder="Mínimo 8 caracteres" />
        </label>
        {target && !self && (
          <div className="field">
            <span>Estado</span>
            <Segmented value={active} onChange={setActive} options={[{ value: 'SI', label: 'Activo' }, { value: 'NO', label: 'Inactivo' }]} />
          </div>
        )}
        {target && !self && target.active && (
          enlace
            ? <EnlaceCompartir enlace={enlace} mensaje={`Hola ${target.fullName}, abra este enlace para crear una contraseña nueva en el sistema de PEGACER DEL LLANO (vence en 24 horas):`} />
            : <button type="button" className="btn" onClick={crearEnlace} disabled={busy} style={{ justifySelf: 'start' }}>
                <LuKeyRound /> Enviarle un enlace para cambiar la contraseña
              </button>
        )}
        {self && <p className="muted small m0">No puede quitarse el rol de administrador ni desactivar su propio usuario.</p>}
        {error && <div className="form-error" role="alert">{error}</div>}
      </form>
    </Modal>
  );
}

function enlaceDemo(tipo: string, fullName: string): Enlace {
  const url = `${window.location.origin}${window.location.pathname}#/${tipo}/DEMO-${Math.random().toString(36).slice(2, 10)}`;
  return { url, expiresAt: new Date(Date.now() + 7 * 86_400_000).toISOString(), correoEnviado: false, fullName };
}

/** Muestra el enlace para copiarlo o mandarlo por WhatsApp. Solo se ve una vez: en la base queda cifrado. */
export function EnlaceCompartir({ enlace, mensaje }: { enlace: Enlace; mensaje: string }) {
  const [copiado, setCopiado] = useState(false);
  const texto = `${mensaje}\n${enlace.url}`;
  async function copiar() {
    try { await navigator.clipboard.writeText(enlace.url); setCopiado(true); } catch { /* el campo queda seleccionado para copiar a mano */ }
  }
  return (
    <div className="share-link">
      {enlace.correoEnviado
        ? <div className="notice m0">Le enviamos el enlace por correo. También puede mandárselo por WhatsApp.</div>
        : <div className="notice m0">Mándele este enlace por WhatsApp. Sirve una sola vez; después de cerrar esta ventana no se puede volver a ver.</div>}
      <input readOnly value={enlace.url} aria-label="Enlace" onFocus={(e) => e.currentTarget.select()} />
      <div className="share-actions">
        <a className="btn btn-whatsapp" href={`https://wa.me/?text=${encodeURIComponent(texto)}`} target="_blank" rel="noopener noreferrer">
          <LuMessageCircle /> Enviar por WhatsApp
        </a>
        <button type="button" className="btn" onClick={copiar}><LuCopy /> {copiado ? 'Copiado' : 'Copiar enlace'}</button>
      </div>
    </div>
  );
}

function InvitarForm({ open, correoActivo, onClose, onSaved }: { open: boolean; correoActivo: boolean; onClose: () => void; onSaved: () => Promise<void> }) {
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState('PRODUCCION');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [enlace, setEnlace] = useState<Enlace | null>(null);

  useLayoutEffect(() => {
    if (!open) return;
    setFullName(''); setEmail(''); setRole('PRODUCCION'); setError(null); setEnlace(null);
  }, [open]);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (!fullName.trim()) return setError('Escriba el nombre completo del trabajador.');
    if (email.trim() && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())) return setError('El correo no es válido.');
    setBusy(true);
    try {
      let r: Enlace;
      if (DEMO_ONLY) {
        r = enlaceDemo('invitacion', fullName.trim());
        const roleName = ROLES.find((x) => x.code === role)!.name;
        demoInvitaciones = [{ id: Date.now(), fullName: fullName.trim(), email: email.trim() || null, role, roleName, createdAt: new Date().toISOString(), expiresAt: r.expiresAt }, ...demoInvitaciones];
      } else {
        r = await apiFetch<Enlace>('/api/invitations', { method: 'POST', body: JSON.stringify({ fullName: fullName.trim(), email: email.trim() || null, role }) });
      }
      setEnlace(r);
      await onSaved();
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  const footer = enlace
    ? <button type="button" className="btn-primary" onClick={onClose}><LuCheck /> Listo</button>
    : (
      <>
        <button type="button" className="btn" onClick={onClose} disabled={busy}>Cancelar</button>
        <button type="submit" form="invite-form" className="btn-primary" disabled={busy}><LuUserPlus /> {busy ? 'Creando…' : 'Crear invitación'}</button>
      </>
    );

  return (
    <Modal open={open} title="Invitar trabajador" onClose={onClose} footer={footer}>
      {enlace ? (
        <div className="form">
          <p className="m0">Invitación para <strong>{enlace.fullName}</strong> lista. Al abrir el enlace, el trabajador escoge su usuario y su contraseña.</p>
          <EnlaceCompartir enlace={enlace} mensaje={`Hola ${enlace.fullName}, la administradora de PEGACER DEL LLANO lo invitó al sistema. Abra este enlace para crear su usuario y contraseña (vence en 7 días):`} />
        </div>
      ) : (
        <form id="invite-form" className="form" onSubmit={submit} noValidate>
          <p className="muted small m0">El trabajador recibe un enlace, escoge su usuario y su contraseña, y entra con el rol que usted elija aquí. Nadie más puede registrarse.</p>
          <div className="form-grid two-cols">
            <label className="field">
              <span>Nombre completo</span>
              <input autoFocus value={fullName} maxLength={120} onChange={(e) => setFullName(e.target.value)} placeholder="Juan Pérez" />
            </label>
            <label className="field">
              <span>Rol</span>
              <select value={role} onChange={(e) => setRole(e.target.value)}>
                {ROLES.map((r) => <option key={r.code} value={r.code}>{r.name}</option>)}
              </select>
            </label>
          </div>
          <p className="muted small m0">{ROLES.find((r) => r.code === role)?.can}</p>
          <label className="field">
            <span>Correo <em>(opcional)</em></span>
            <input type="email" value={email} maxLength={120} onChange={(e) => setEmail(e.target.value)} placeholder="juan@correo.com" />
          </label>
          <p className="muted small m0">
            {correoActivo
              ? 'Si escribe el correo, le enviamos la invitación. Siempre podrá mandarla también por WhatsApp.'
              : 'El envío por correo no está activo: después de crearla, mande el enlace por WhatsApp.'}
          </p>
          {error && <div className="form-error" role="alert">{error}</div>}
        </form>
      )}
    </Modal>
  );
}
