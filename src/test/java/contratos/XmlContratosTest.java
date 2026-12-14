package contratos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Casos de prueba de la lectura y escritura del XML. */
class XmlContratosTest {

    @TempDir
    Path tmp;

    private Document muestra() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/contratos-muestra.xml")) {
            return XmlContratos.cargar(in);
        }
    }

    @Test
    void leeTodosLosContratosDeLaMuestra() throws Exception {
        XmlContratos.ResultadoLectura r = XmlContratos.leerContratos(muestra());
        assertEquals(8, r.contratos().size());
        assertTrue(r.avisos().isEmpty());

        Contrato primero = r.contratos().get(0);
        assertEquals("B41527573", primero.nif());
        assertEquals("LIMPIEZAS LICOE SL", primero.adjudicatario());
        assertEquals(LocalDate.of(2026, 7, 8), primero.fechaAdjudicacion());
        assertEquals(new BigDecimal("54389.5"), primero.importeTotal());
        assertEquals(8, primero.proveedoresConsultados());
        assertEquals("Abierto Simplificado", primero.tipoContrato());
    }

    @Test
    void proveedoresConGuionSeGuardaComoNulo() throws Exception {
        Contrato iberdrola = XmlContratos.leerContratos(muestra()).contratos().get(6);
        assertEquals("IBERDROLA CLIENTES SA", iberdrola.adjudicatario());
        assertNull(iberdrola.proveedoresConsultados());
    }

    @Test
    void juntaElTextoDeCeldasConFormatoInterno() throws Exception {
        Contrato ultimo = XmlContratos.leerContratos(muestra()).contratos().get(7);
        assertTrue(ultimo.objeto().startsWith("PRIMERA PRÓRROGA DEL CONTRATO Sº DE RECOGIDA"));
    }

    @Test
    void ficheroInexistenteLanzaError() {
        ContratoXmlException e = assertThrows(ContratoXmlException.class,
                () -> XmlContratos.cargar(tmp.resolve("no-existe.xml")));
        assertTrue(e.getMessage().contains("No existe"));
    }

    @Test
    void xmlMalFormadoLanzaError() {
        byte[] roto = "<Workbook><Row><Cell></Row>".getBytes(StandardCharsets.UTF_8);
        ContratoXmlException e = assertThrows(ContratoXmlException.class, () -> XmlContratos.cargar(roto));
        assertTrue(e.getMessage().contains("mal formado"));
    }

    @Test
    void paginaHtmlEnLugarDeXmlLanzaError() {
        // Lo que devuelve el enlace antiguo del guion (error 404 en HTML)
        byte[] html = "<!DOCTYPE html><html><head><title>Error 404</title></head></html>".getBytes(StandardCharsets.UTF_8);
        assertThrows(ContratoXmlException.class, () -> XmlContratos.cargar(html));
    }

    @Test
    void xmlSinCabeceraLanzaError() throws Exception {
        String xml = "<Workbook xmlns='urn:schemas-microsoft-com:office:spreadsheet'><Worksheet><Table>"
                + "<Row><Cell><Data>hola</Data></Cell></Row></Table></Worksheet></Workbook>";
        Document doc = XmlContratos.cargar(xml.getBytes(StandardCharsets.UTF_8));
        assertThrows(ContratoXmlException.class, () -> XmlContratos.leerContratos(doc));
    }

    @Test
    void filaConFechaErroneaSeDescartaConAviso() throws Exception {
        String xml = Files.readString(Path.of(getClass().getResource("/contratos-muestra.xml").toURI()))
                .replace("10.07.2026", "31.02.2026");
        XmlContratos.ResultadoLectura r = XmlContratos.leerContratos(
                XmlContratos.cargar(xml.getBytes(StandardCharsets.UTF_8)));
        assertEquals(7, r.contratos().size());
        assertEquals(1, r.avisos().size());
        assertTrue(r.avisos().get(0).contains("fecha no válida"));
    }

    @Test
    void conversionesDeValores() {
        assertEquals(LocalDate.of(2026, 9, 2), XmlContratos.parsearFecha("02/09/2026"));
        assertEquals(new BigDecimal("1234.56"), XmlContratos.parsearImporte("1.234,56 €"));
        assertNull(XmlContratos.parsearEnteroOpcional("-"));
        assertThrows(IllegalArgumentException.class, () -> XmlContratos.parsearImporte("mucho"));
    }

    @Test
    void elXmlDeSalidaNoTieneTipoDeContrato() throws Exception {
        Document doc = muestra();
        int eliminadas = XmlContratos.eliminarColumna(doc, XmlContratos.COL_TIPO);
        assertEquals(11, eliminadas); // título + cabecera + 8 contratos + fila vacía final

        Path salida = tmp.resolve("salida/contratos-sin-tipo.xml");
        XmlContratos.guardar(doc, salida);
        String texto = Files.readString(salida);
        assertFalse(texto.contains("TIPO CONTRATO"));
        assertFalse(texto.contains("Abierto Simplificado"));
        assertFalse(texto.contains("Primera Prórroga"));

        // El fichero de salida se vuelve a leer y conserva el resto de columnas
        Document releido = XmlContratos.cargar(salida);
        var filas = releido.getElementsByTagNameNS(XmlContratos.NS_SS, "Row");
        Map<Integer, String> cabecera = XmlContratos.celdasDeFila((org.w3c.dom.Element) filas.item(1));
        assertEquals(7, cabecera.size());
        assertEquals("PROVEEDORES CONSULTADOS", cabecera.get(7));
        // Los anchos de columna también se ajustan: 7 columnas (el último <Column> pasa a Span=0)
        var columnas = releido.getElementsByTagNameNS(XmlContratos.NS_SS, "Column");
        assertEquals(7, columnas.getLength());
        assertEquals("0", ((org.w3c.dom.Element) columnas.item(6)).getAttributeNS(XmlContratos.NS_SS, "Span"));
    }

    @Test
    void eliminarColumnaQueNoExisteLanzaError() throws Exception {
        assertThrows(ContratoXmlException.class,
                () -> XmlContratos.eliminarColumna(muestra(), "COLUMNA INVENTADA"));
    }
}
