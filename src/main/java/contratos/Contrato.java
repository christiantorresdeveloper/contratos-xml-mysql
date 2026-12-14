package contratos;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Un contrato menor tal y como aparece en una fila del XML de la Junta.
 *
 * @param nif                    NIF de la empresa adjudicataria
 * @param adjudicatario          nombre de la empresa
 * @param objetoGenerico         categoría (p. ej. SEDE/MANTENIMIENTO)
 * @param objeto                 descripción del contrato
 * @param fechaAdjudicacion      fecha en la que se adjudicó
 * @param importeTotal           importe en euros
 * @param proveedoresConsultados número de proveedores consultados; null si el XML trae "-"
 * @param tipoContrato           tipo de contrato (Menor, Abierto Simplificado, Prórroga...)
 */
public record Contrato(
        String nif,
        String adjudicatario,
        String objetoGenerico,
        String objeto,
        LocalDate fechaAdjudicacion,
        BigDecimal importeTotal,
        Integer proveedoresConsultados,
        String tipoContrato) {
}
