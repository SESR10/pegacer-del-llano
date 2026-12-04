/**
 * Datos del Responsable del Tratamiento (Ley 1581 de 2012, art. 17 y Decreto 1377 de 2013, art. 13).
 * Tomados del RUT de la DIAN (actualizado el 2026-01-02). La política debe revisarla un abogado. Ver docs/LEGAL-Y-SEGURIDAD.md.
 */
export const EMPRESA = {
  /** Titular según el RUT (persona natural). */
  razonSocial: 'Hilda Fernanda Sabogal Roa',
  /** Nombre comercial con el que se conoce el negocio (casilla 36 del RUT). */
  nombreComercial: 'PEGACER DEL LLANO',
  tipoPersona: 'Persona natural',
  nit: '1022371016-1',
  domicilio: 'Villavicencio, Meta',
  direccion: 'Calle 1 # 24-03, barrio Remansos de Rosa Blanca, Villavicencio, Meta',
  correoDatos: 'pegacerdelllano@gmail.com',
  telefono: '310 752 0074',
  /** Área o persona que atiende consultas y reclamos (Decreto 1377, art. 13 num. 5). */
  areaResponsable: 'Gerencia (Hilda Fernanda Sabogal Roa, propietaria)',
  /** País donde está el servidor del proveedor de nube (Railway). Confirmar la región en Railway. */
  paisServidor: 'Estados Unidos de América',
};

/**
 * Versión vigente de la política. Debe ser IGUAL a app.privacidad.version del backend (application.yml).
 * Si se cambia el texto de la política, cambie ambas: todos los usuarios la aceptarán de nuevo al entrar.
 */
export const POLITICA_VERSION = '2026-12-04';
