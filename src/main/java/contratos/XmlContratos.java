package contratos;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lectura y escritura del XML de contratos con DOM.
 *
 * El fichero de la Junta es una hoja de cálculo en formato "XML Spreadsheet 2003"
 * (SpreadsheetML): Workbook > Worksheet > Table > Row > Cell > Data.
 * La primera fila con "N.I.F." es la cabecera; las siguientes son los contratos.
 */
public class XmlContratos {

    /** Espacio de nombres de SpreadsheetML (prefijo "ss" o espacio por defecto). */
    public static final String NS_SS = "urn:schemas-microsoft-com:office:spreadsheet";

    public static final String COL_NIF = "N.I.F.";
    public static final String COL_ADJUDICATARIO = "ADJUDICATARIO";
    public static final String COL_OBJETO_GENERICO = "OBJETO GENÉRICO";
    public static final String COL_OBJETO = "OBJETO";
    public static final String COL_FECHA = "FECHA ADJUDICACIÓN";
    public static final String COL_IMPORTE = "IMPORTE TOTAL";
    public static final String COL_PROVEEDORES = "PROVEEDORES CONSULTADOS";
    public static final String COL_TIPO = "TIPO CONTRATO";

    private static final List<String> COLUMNAS_OBLIGATORIAS = List.of(
            COL_NIF, COL_ADJUDICATARIO, COL_OBJETO_GENERICO, COL_OBJETO,
            COL_FECHA, COL_IMPORTE, COL_PROVEEDORES, COL_TIPO);

    // STRICT: rechaza fechas imposibles como 31.02.2026 (en modo normal Java la cambiaría a 28.02)
    private static final List<DateTimeFormatter> FORMATOS_FECHA = List.of(
            DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ISO_LOCAL_DATE);

    /** Resultado de leer el XML: los contratos válidos y avisos de las filas descartadas. */
    public record ResultadoLectura(List<Contrato> contratos, List<String> avisos) {
    }

    // ------------------------------------------------------------------ carga

    /** Carga un fichero XML del disco en un árbol DOM. */
    public static Document cargar(Path fichero) throws ContratoXmlException {
        if (!Files.exists(fichero)) {
            throw new ContratoXmlException("No existe el fichero XML: " + fichero.toAbsolutePath());
        }
        try (InputStream in = Files.newInputStream(fichero)) {
            return cargar(in);
        } catch (IOException e) {
            throw new ContratoXmlException("No se pudo leer el fichero " + fichero, e);
        }
    }

    /** Carga un XML ya descargado (bytes) en un árbol DOM. */
    public static Document cargar(byte[] contenido) throws ContratoXmlException {
        return cargar(new ByteArrayInputStream(contenido));
    }

    /** Carga un XML desde un flujo de entrada en un árbol DOM. */
    public static Document cargar(InputStream in) throws ContratoXmlException {
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true); // necesario por los prefijos ss:, x:, html:
            // Seguridad: no resolver entidades externas (ataques XXE)
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder constructor = fabrica.newDocumentBuilder();
            Document doc = constructor.parse(in);
            doc.getDocumentElement().normalize();
            return doc;
        } catch (SAXException e) {
            throw new ContratoXmlException("El XML está mal formado: " + e.getMessage(), e);
        } catch (ParserConfigurationException | IOException e) {
            throw new ContratoXmlException("Error al preparar o leer el XML: " + e.getMessage(), e);
        }
    }

    // ---------------------------------------------------------------- lectura

    /** Recorre las filas del documento y las convierte en objetos Contrato. */
    public static ResultadoLectura leerContratos(Document doc) throws ContratoXmlException {
        NodeList filas = doc.getElementsByTagNameNS(NS_SS, "Row");
        int filaCabecera = buscarFilaCabecera(filas);
        if (filaCabecera < 0) {
            throw new ContratoXmlException("No se encontró la fila de cabecera (columna \"" + COL_NIF + "\").");
        }
        Map<String, Integer> columnas = indicesDeCabecera((Element) filas.item(filaCabecera));
        for (String obligatoria : COLUMNAS_OBLIGATORIAS) {
            if (!columnas.containsKey(obligatoria)) {
                throw new ContratoXmlException("Falta la columna obligatoria \"" + obligatoria + "\".");
            }
        }

        List<Contrato> contratos = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        for (int i = filaCabecera + 1; i < filas.getLength(); i++) {
            Map<Integer, String> celdas = celdasDeFila((Element) filas.item(i));
            if (celdas.values().stream().allMatch(String::isEmpty)) {
                continue; // fila vacía (el fichero termina con una)
            }
            try {
                contratos.add(new Contrato(
                        celdas.getOrDefault(columnas.get(COL_NIF), ""),
                        celdas.getOrDefault(columnas.get(COL_ADJUDICATARIO), ""),
                        celdas.getOrDefault(columnas.get(COL_OBJETO_GENERICO), ""),
                        celdas.getOrDefault(columnas.get(COL_OBJETO), ""),
                        parsearFecha(celdas.get(columnas.get(COL_FECHA))),
                        parsearImporte(celdas.get(columnas.get(COL_IMPORTE))),
                        parsearEnteroOpcional(celdas.get(columnas.get(COL_PROVEEDORES))),
                        celdas.getOrDefault(columnas.get(COL_TIPO), "")));
            } catch (IllegalArgumentException e) {
                avisos.add("Fila " + (i + 1) + " descartada: " + e.getMessage());
            }
        }
        return new ResultadoLectura(contratos, avisos);
    }

    private static int buscarFilaCabecera(NodeList filas) {
        for (int i = 0; i < filas.getLength(); i++) {
            if (celdasDeFila((Element) filas.item(i)).containsValue(COL_NIF)) {
                return i;
            }
        }
        return -1;
    }

    private static Map<String, Integer> indicesDeCabecera(Element filaCabecera) {
        Map<String, Integer> indices = new HashMap<>();
        celdasDeFila(filaCabecera).forEach((indice, texto) -> {
            if (!texto.isEmpty()) {
                indices.put(texto.toUpperCase(), indice);
            }
        });
        return indices;
    }

    /**
     * Devuelve el texto de cada celda de una fila según su posición (empezando en 1).
     * En SpreadsheetML una celda puede saltar posiciones con el atributo ss:Index.
     */
    static Map<Integer, String> celdasDeFila(Element fila) {
        Map<Integer, String> celdas = new HashMap<>();
        for (Element celda : hijosCelda(fila)) {
            int indice = indiceLogico(celda, celdas.isEmpty() ? 0 : ultimaPosicion(celdas));
            celdas.put(indice, textoDeCelda(celda));
        }
        return celdas;
    }

    private static int ultimaPosicion(Map<Integer, String> celdas) {
        return celdas.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    private static int indiceLogico(Element celda, int anterior) {
        String explicito = celda.getAttributeNS(NS_SS, "Index");
        return explicito.isEmpty() ? anterior + 1 : Integer.parseInt(explicito);
    }

    private static List<Element> hijosCelda(Element fila) {
        List<Element> celdas = new ArrayList<>();
        for (Node n = fila.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && NS_SS.equals(e.getNamespaceURI()) && "Cell".equals(e.getLocalName())) {
                celdas.add(e);
            }
        }
        return celdas;
    }

    /** Texto del elemento Data de la celda, con los espacios normalizados. */
    private static String textoDeCelda(Element celda) {
        NodeList datos = celda.getElementsByTagNameNS(NS_SS, "Data");
        if (datos.getLength() == 0) {
            return "";
        }
        // getTextContent() también junta el texto de los <Font> que hay dentro de algunos Data
        return datos.item(0).getTextContent().replace(' ', ' ').replaceAll("\\s+", " ").trim();
    }

    static LocalDate parsearFecha(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException("fecha de adjudicación vacía");
        }
        for (DateTimeFormatter formato : FORMATOS_FECHA) {
            try {
                return LocalDate.parse(texto, formato);
            } catch (DateTimeParseException ignorada) {
                // se prueba el siguiente formato
            }
        }
        throw new IllegalArgumentException("fecha no válida \"" + texto + "\"");
    }

    static BigDecimal parsearImporte(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException("importe vacío");
        }
        String limpio = texto.replace("€", "").trim();
        if (limpio.contains(",")) { // formato español: 1.234,56
            limpio = limpio.replace(".", "").replace(',', '.');
        }
        try {
            return new BigDecimal(limpio);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("importe no válido \"" + texto + "\"");
        }
    }

    static Integer parsearEnteroOpcional(String texto) {
        if (texto == null || texto.isBlank() || texto.equals("-")) {
            return null;
        }
        try {
            return (int) Double.parseDouble(texto);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("número de proveedores no válido \"" + texto + "\"");
        }
    }

    // --------------------------------------------------------------- escritura

    /**
     * Quita del documento la columna indicada (cabecera y datos de todas las filas).
     * El resultado sigue siendo una hoja de cálculo válida que se puede abrir con Excel o LibreOffice.
     *
     * @return número de celdas eliminadas
     */
    public static int eliminarColumna(Document doc, String nombreColumna) throws ContratoXmlException {
        NodeList filas = doc.getElementsByTagNameNS(NS_SS, "Row");
        int filaCabecera = buscarFilaCabecera(filas);
        Integer columna = filaCabecera < 0 ? null
                : indicesDeCabecera((Element) filas.item(filaCabecera)).get(nombreColumna.toUpperCase());
        if (columna == null) {
            throw new ContratoXmlException("No existe la columna \"" + nombreColumna + "\" en el XML.");
        }

        int eliminadas = 0;
        for (int i = 0; i < filas.getLength(); i++) {
            if (eliminarCeldaDeFila((Element) filas.item(i), columna)) {
                eliminadas++;
            }
        }
        ajustarDefinicionColumnas(doc, columna);
        return eliminadas;
    }

    /** Elimina la celda que ocupa la posición indicada y corrige los ss:Index de las siguientes. */
    private static boolean eliminarCeldaDeFila(Element fila, int columna) {
        List<Element> celdas = hijosCelda(fila);
        int posicion = 0;
        for (int i = 0; i < celdas.size(); i++) {
            Element celda = celdas.get(i);
            posicion = indiceLogico(celda, posicion);
            if (posicion == columna) {
                boolean teniaSalto = celda.hasAttributeNS(NS_SS, "Index");
                fila.removeChild(celda);
                // Las celdas posteriores retroceden una posición
                for (int j = i + 1; j < celdas.size(); j++) {
                    Element siguiente = celdas.get(j);
                    if (siguiente.hasAttributeNS(NS_SS, "Index")) {
                        int idx = Integer.parseInt(siguiente.getAttributeNS(NS_SS, "Index"));
                        siguiente.setAttributeNS(NS_SS, "ss:Index", String.valueOf(idx - 1));
                    } else if (j == i + 1 && teniaSalto) {
                        siguiente.setAttributeNS(NS_SS, "ss:Index", String.valueOf(columna));
                    }
                }
                return true;
            }
            if (posicion > columna) {
                // La fila no tiene celda en esa posición, pero las siguientes sí se desplazan
                for (int j = i; j < celdas.size(); j++) {
                    Element siguiente = celdas.get(j);
                    if (siguiente.hasAttributeNS(NS_SS, "Index")) {
                        int idx = Integer.parseInt(siguiente.getAttributeNS(NS_SS, "Index"));
                        siguiente.setAttributeNS(NS_SS, "ss:Index", String.valueOf(idx - 1));
                    }
                }
                return false;
            }
        }
        return false;
    }

    /** Ajusta los elementos <Column> (anchos de columna) y el contador de columnas de la tabla. */
    private static void ajustarDefinicionColumnas(Document doc, int columna) {
        NodeList tablas = doc.getElementsByTagNameNS(NS_SS, "Table");
        for (int t = 0; t < tablas.getLength(); t++) {
            Element tabla = (Element) tablas.item(t);
            String total = tabla.getAttributeNS(NS_SS, "ExpandedColumnCount");
            if (!total.isEmpty()) {
                tabla.setAttributeNS(NS_SS, "ss:ExpandedColumnCount", String.valueOf(Integer.parseInt(total) - 1));
            }
            int posicion = 0;
            for (Node n = tabla.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!(n instanceof Element col) || !"Column".equals(col.getLocalName())) {
                    continue;
                }
                int inicio = indiceLogico(col, posicion);
                String spanTexto = col.getAttributeNS(NS_SS, "Span");
                int span = spanTexto.isEmpty() ? 0 : Integer.parseInt(spanTexto);
                posicion = inicio + span;
                if (columna >= inicio && columna <= posicion) {
                    if (span > 0) {
                        col.setAttributeNS(NS_SS, "ss:Span", String.valueOf(span - 1));
                    } else {
                        tabla.removeChild(col);
                    }
                    return;
                }
            }
        }
    }

    /** Guarda el árbol DOM en un fichero XML (UTF-8, con sangría). */
    public static void guardar(Document doc, Path destino) throws ContratoXmlException {
        try {
            if (destino.getParent() != null) {
                Files.createDirectories(destino.getParent());
            }
            Transformer transformador = TransformerFactory.newInstance().newTransformer();
            transformador.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformador.setOutputProperty(OutputKeys.INDENT, "yes");
            transformador.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            transformador.transform(new DOMSource(doc), new StreamResult(destino.toFile()));
        } catch (IOException | TransformerException e) {
            throw new ContratoXmlException("No se pudo escribir el XML de salida: " + e.getMessage(), e);
        }
    }
}
