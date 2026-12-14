package contratos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas del DAO contra una base de datos H2 en memoria en modo MySQL,
 * para no depender de tener MySQL arrancado al ejecutar los tests.
 */
class ContratoDAOTest {

    private ConexionBD conexion;
    private ContratoDAO dao;

    private static Contrato contrato(String nif, Integer proveedores) {
        return new Contrato(nif, "EMPRESA " + nif, "SEDE/MANTENIMIENTO", "Objeto de prueba",
                LocalDate.of(2026, 7, 8), new BigDecimal("100.50"), proveedores, "Menor");
    }

    @BeforeEach
    void preparar() throws SQLException {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        conexion = new ConexionBD(url, "sa", "");
        dao = new ContratoDAO(conexion);
        dao.crearTabla();
    }

    @Test
    void insertaYCuentaContratos() throws SQLException {
        assertEquals(2, dao.recargar(List.of(contrato("A1", 3), contrato("B2", null))));
        assertEquals(2, dao.contar());
    }

    @Test
    void ejecutarDosVecesNoDuplica() throws SQLException {
        dao.recargar(List.of(contrato("A1", 3), contrato("B2", 1)));
        dao.recargar(List.of(contrato("A1", 3), contrato("B2", 1)));
        assertEquals(2, dao.contar());
    }

    @Test
    void guardaNuloCuandoNoHayProveedores() throws SQLException {
        dao.recargar(List.of(contrato("B2", null)));
        try (Connection con = conexion.abrir();
             ResultSet rs = con.createStatement().executeQuery("SELECT proveedores_consultados FROM contrato")) {
            rs.next();
            rs.getInt(1);
            assertTrue(rs.wasNull());
        }
    }

    @Test
    void siFallaUnaInsercionNoSeGuardaNada() throws SQLException {
        dao.recargar(List.of(contrato("A1", 3)));
        Contrato sinNif = contrato(null, 1); // nif es NOT NULL en la tabla
        assertThrows(SQLException.class, () -> dao.recargar(List.of(contrato("C3", 2), sinNif)));
        assertEquals(1, dao.contar()); // la transacción se deshizo y se conserva lo anterior
    }

    @Test
    void credencialesIncorrectasLanzanSQLException() {
        ConexionBD mala = new ConexionBD("jdbc:mysql://localhost:1/noexiste?connectTimeout=1000", "x", "y");
        assertThrows(SQLException.class, () -> new ContratoDAO(mala).crearTabla());
    }
}
