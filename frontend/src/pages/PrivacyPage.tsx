import styles from './PrivacyPage.module.css';

const LAST_UPDATED = '30 de diciembre de 2026';

function contactText(): string {
  const contact = (import.meta.env.VITE_PRIVACY_CONTACT as string | undefined)?.trim();
  return contact
    ? contact
    : 'el profesor responsable de tu grupo, quien administra tus datos dentro del sistema';
}

export default function PrivacyPage() {
  return (
    <article className={styles.page} aria-labelledby="privacy-title">
      <h1 id="privacy-title">Aviso de privacidad</h1>
      <p className={styles.updated}>Última actualización: {LAST_UPDATED}</p>

      <p className={styles.note}>
        AsistenciaQR es un proyecto de portafolio y esta instancia es una demostración. No ingreses
        datos reales que no quieras compartir.
      </p>

      <section aria-labelledby="privacy-owner">
        <h2 id="privacy-owner">Responsable</h2>
        <p>
          El sistema es un proyecto personal de portafolio. Para dudas o solicitudes sobre tus
          datos, contacta a {contactText()}.
        </p>
      </section>

      <section aria-labelledby="privacy-data">
        <h2 id="privacy-data">Datos que recabamos</h2>
        <ul>
          <li>
            <strong>Profesores:</strong> nombre y correo electrónico, guardados en el servicio de
            autenticación (Amazon Cognito). La contraseña nunca la vemos ni la guardamos.
          </li>
          <li>
            <strong>Alumnos:</strong> matrícula, nombre y correo que captura el profesor, y los
            registros de asistencia de cada sesión con su estado y hora.
          </li>
          <li>
            <strong>Identificador del dispositivo:</strong> un código aleatorio que tu navegador
            guarda localmente. El servidor solo almacena una huella cifrada (hash) de ese código y
            la borra automáticamente un día después de terminar la sesión de clase.
          </li>
          <li>
            <strong>Dirección IP e identificador del dispositivo para limitar intentos:</strong> se
            usan solo como hash para evitar abusos y se borran en unos 2 minutos.
          </li>
        </ul>
      </section>

      <section aria-labelledby="privacy-purpose">
        <h2 id="privacy-purpose">Finalidad</h2>
        <p>
          Usamos los datos únicamente para registrar y consultar la asistencia a clase, generar
          reportes para el profesor y proteger el sistema contra registros fraudulentos.
        </p>
      </section>

      <section aria-labelledby="privacy-transfer">
        <h2 id="privacy-transfer">Transferencias</h2>
        <p>
          No vendemos, compartimos ni transferimos tus datos a terceros, ni los usamos con fines
          comerciales o publicitarios.
        </p>
      </section>

      <section aria-labelledby="privacy-retention">
        <h2 id="privacy-retention">Conservación</h2>
        <p>
          Los datos de alumnos y asistencia se conservan mientras el profesor mantenga el grupo. Los
          reportes generados se eliminan un día después de crearse y los archivos CSV se borran al
          terminar de procesarse.
        </p>
      </section>

      <section aria-labelledby="privacy-deletion">
        <h2 id="privacy-deletion">Cómo solicitar la eliminación</h2>
        <p>
          Pide la eliminación a tu profesor. El profesor puede eliminarte de forma definitiva, lo
          que anonimiza tu nombre y correo en todos los registros.
        </p>
      </section>

      <section aria-labelledby="privacy-rights">
        <h2 id="privacy-rights">Tus derechos</h2>
        <p>
          En México puedes ejercer tus derechos de acceso, rectificación, cancelación y oposición
          (ARCO) sobre tus datos personales mediante el contacto indicado arriba. Este aviso es
          informativo y no constituye asesoría legal.
        </p>
      </section>
    </article>
  );
}
