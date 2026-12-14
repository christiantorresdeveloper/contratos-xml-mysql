package contratos;

import org.w3c.dom.Document;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;

/**
 * Programa principal:
 * 1. Lee la configuración (config.properties).
 * 2. Obtiene el XML de contratos (de una URL o de un fichero local) y lo carga con DOM.
 * 3. Convierte cada fila en un objeto Contrato.
 * 4. Guarda los contratos en MySQL con JDBC.
 * 5. Quita la columna TIPO CONTRATO del árbol DOM y escribe el XML de salida.
 */
public class Main {

    public static void main(String[] args) {
        Path ficheroConfig = Path.of(args.length > 0 ? args[0] : "config.properties");
        try {
            Configuracion config = new Configuracion(ficheroConfig);

            System.out.println("1) Leyendo XML de: " + config.get("xml.origen"));
            Document doc = obtenerDocumento(config.get("xml.origen"));

            XmlContratos.ResultadoLectura lectura = XmlContratos.leerContratos(doc);
            System.out.println("   Contratos leídos: " + lectura.contratos().size());
            lectura.avisos().forEach(aviso -> System.out.println("   AVISO: " + aviso));

            System.out.println("2) Guardando en la base de datos...");
            ConexionBD conexion = new ConexionBD(
                    config.get("db.url"), config.get("db.usuario"), config.get("db.password"));
            ContratoDAO dao = new ContratoDAO(conexion);
            dao.crearTabla();
            int insertados = dao.recargar(lectura.contratos());
            System.out.println("   Filas insertadas: " + insertados + " (total en la tabla: " + dao.contar() + ")");

            System.out.println("3) Generando XML sin la columna " + XmlContratos.COL_TIPO + "...");
            int celdas = XmlContratos.eliminarColumna(doc, XmlContratos.COL_TIPO);
            Path salida = Path.of(config.get("xml.salida"));
            XmlContratos.guardar(doc, salida);
            System.out.println("   Celdas eliminadas: " + celdas + ". Fichero creado: " + salida.toAbsolutePath());

            System.out.println("Proceso terminado correctamente.");
        } catch (ContratoXmlException e) {
            System.err.println("ERROR en el XML: " + e.getMessage());
            System.exit(1);
        } catch (SQLException e) {
            System.err.println("ERROR en la base de datos (código " + e.getErrorCode() + ", estado "
                    + e.getSQLState() + "): " + e.getMessage());
            System.err.println("Comprueba que MySQL está arrancado y que usuario y contraseña de config.properties son correctos.");
            System.exit(2);
        } catch (IOException | IllegalStateException e) {
            System.err.println("ERROR de configuración: " + e.getMessage());
            System.exit(3);
        }
    }

    /** Si el origen empieza por http lo descarga; si no, lo trata como ruta de fichero. */
    static Document obtenerDocumento(String origen) throws ContratoXmlException {
        if (!origen.startsWith("http://") && !origen.startsWith("https://")) {
            return XmlContratos.cargar(Path.of(origen));
        }
        try {
            HttpClient cliente = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(15))
                    .build();
            HttpResponse<byte[]> respuesta = cliente.send(
                    HttpRequest.newBuilder(URI.create(origen)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (respuesta.statusCode() != 200) {
                throw new ContratoXmlException("El servidor respondió con el código HTTP "
                        + respuesta.statusCode() + " al descargar " + origen);
            }
            return XmlContratos.cargar(respuesta.body());
        } catch (IOException e) {
            throw new ContratoXmlException("No se pudo descargar el XML: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ContratoXmlException("Descarga interrumpida", e);
        }
    }
}
