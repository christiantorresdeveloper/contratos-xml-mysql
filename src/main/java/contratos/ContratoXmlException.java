package contratos;

/** Error al leer o escribir el XML de contratos (fichero inexistente, mal formado, etc.). */
public class ContratoXmlException extends Exception {
    public ContratoXmlException(String mensaje) {
        super(mensaje);
    }

    public ContratoXmlException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
