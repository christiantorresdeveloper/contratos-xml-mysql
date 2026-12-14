package contratos;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Abre conexiones JDBC con la base de datos.
 * El driver de MySQL (mysql-connector-j) se registra solo al estar en el classpath,
 * por eso no hace falta Class.forName("com.mysql.cj.jdbc.Driver").
 */
public class ConexionBD {

    private final String url;
    private final String usuario;
    private final String password;

    public ConexionBD(String url, String usuario, String password) {
        this.url = url;
        this.usuario = usuario;
        this.password = password;
    }

    public Connection abrir() throws SQLException {
        return DriverManager.getConnection(url, usuario, password);
    }
}
