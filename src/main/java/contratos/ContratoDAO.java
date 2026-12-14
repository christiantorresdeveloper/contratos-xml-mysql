package contratos;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.List;

/** Operaciones sobre la tabla "contrato" (patrón DAO: Data Access Object). */
public class ContratoDAO {

    static final String SQL_CREAR_TABLA = """
            CREATE TABLE IF NOT EXISTS contrato (
                id                      INT AUTO_INCREMENT PRIMARY KEY,
                nif                     VARCHAR(15)   NOT NULL,
                adjudicatario           VARCHAR(255)  NOT NULL,
                objeto_generico         VARCHAR(100),
                objeto                  VARCHAR(1000),
                fecha_adjudicacion      DATE          NOT NULL,
                importe_total           DECIMAL(12,2) NOT NULL,
                proveedores_consultados INT           NULL,
                tipo_contrato           VARCHAR(60)
            )""";

    private static final String SQL_INSERTAR = """
            INSERT INTO contrato (nif, adjudicatario, objeto_generico, objeto, fecha_adjudicacion,
                                  importe_total, proveedores_consultados, tipo_contrato)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)""";

    private final ConexionBD conexion;

    public ContratoDAO(ConexionBD conexion) {
        this.conexion = conexion;
    }

    /** Crea la tabla si todavía no existe. */
    public void crearTabla() throws SQLException {
        try (Connection con = conexion.abrir(); Statement st = con.createStatement()) {
            st.executeUpdate(SQL_CREAR_TABLA);
        }
    }

    /**
     * Sustituye el contenido de la tabla por la lista de contratos.
     * Se hace en una transacción: si falla una inserción, no se guarda nada
     * y la tabla queda como estaba. Así el programa se puede ejecutar varias veces sin duplicar datos.
     *
     * @return número de filas insertadas
     */
    public int recargar(List<Contrato> contratos) throws SQLException {
        try (Connection con = conexion.abrir()) {
            con.setAutoCommit(false);
            try (Statement borrar = con.createStatement();
                 PreparedStatement ps = con.prepareStatement(SQL_INSERTAR)) {
                borrar.executeUpdate("DELETE FROM contrato");
                for (Contrato c : contratos) {
                    ps.setString(1, c.nif());
                    ps.setString(2, c.adjudicatario());
                    ps.setString(3, c.objetoGenerico());
                    ps.setString(4, c.objeto());
                    ps.setDate(5, Date.valueOf(c.fechaAdjudicacion()));
                    ps.setBigDecimal(6, c.importeTotal());
                    if (c.proveedoresConsultados() == null) {
                        ps.setNull(7, Types.INTEGER);
                    } else {
                        ps.setInt(7, c.proveedoresConsultados());
                    }
                    ps.setString(8, c.tipoContrato());
                    ps.addBatch(); // se acumulan y se envían juntas
                }
                int insertadas = 0;
                for (int n : ps.executeBatch()) {
                    // Algunos drivers devuelven SUCCESS_NO_INFO (-2) en lugar del número de filas
                    insertadas += n == Statement.SUCCESS_NO_INFO ? 1 : Math.max(n, 0);
                }
                con.commit();
                return insertadas;
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }

    /** Número de contratos guardados en la tabla. */
    public int contar() throws SQLException {
        try (Connection con = conexion.abrir();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM contrato")) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
