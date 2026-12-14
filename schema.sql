-- Estructura de la base de datos (el programa la crea solo; este script es por si quieres crearla a mano).
CREATE DATABASE IF NOT EXISTS contratos_junta CHARACTER SET utf8mb4 COLLATE utf8mb4_spanish_ci;
USE contratos_junta;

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
);

-- Consultas útiles para el análisis de oportunidades
-- Gasto por categoría:
--   SELECT objeto_generico, COUNT(*) AS contratos, SUM(importe_total) AS total
--   FROM contrato GROUP BY objeto_generico ORDER BY total DESC;
-- Contratos adjudicados consultando a un solo proveedor (posible oportunidad de competir):
--   SELECT adjudicatario, objeto, importe_total FROM contrato WHERE proveedores_consultados = 1;
