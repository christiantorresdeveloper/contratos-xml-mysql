package contratos;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Lee los parámetros del programa desde el fichero config.properties. */
public class Configuracion {

    private final Properties propiedades = new Properties();

    public Configuracion(Path fichero) throws IOException {
        if (!Files.exists(fichero)) {
            throw new IOException("No se encuentra " + fichero.toAbsolutePath()
                    + ". Copia config.example.properties como config.properties y rellena tus datos.");
        }
        try (InputStream in = Files.newInputStream(fichero)) {
            propiedades.load(in);
        }
    }

    public String get(String clave) {
        String valor = propiedades.getProperty(clave);
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException("Falta la propiedad \"" + clave + "\" en config.properties");
        }
        return valor.trim();
    }
}
