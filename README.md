# Contratos menores de la Junta de Andalucía: de XML a MySQL

![Java 21](https://img.shields.io/badge/Java-21-orange) ![MySQL](https://img.shields.io/badge/MySQL-8-blue) ![JUnit 5](https://img.shields.io/badge/JUnit-5-green) ![Maven](https://img.shields.io/badge/build-Maven-red)

Herramienta de línea de comandos en Java que convierte datos abiertos de la administración pública en una base de datos consultable. Lee el fichero de contratos menores que publica la Junta de Andalucía, lo carga en MySQL y genera una versión anonimizada del XML sin el tipo de contrato.

Proyecto desarrollado durante el ciclo de **Desarrollo de Aplicaciones Multiplataforma (DAM)**, módulo de Acceso a Datos.

## Qué demuestra este proyecto

- Procesado de XML real con **DOM**, incluido el formato SpreadsheetML de Excel con espacios de nombres y celdas que saltan columnas (`ss:Index`).
- Modificación de un árbol DOM y serialización con **Transformer**, manteniendo un fichero válido que se abre con Excel o LibreOffice.
- Acceso a base de datos con **JDBC**: `PreparedStatement`, inserción por lotes y **transacciones** con rollback.
- Seguridad básica: protección contra **XXE** al parsear XML y credenciales fuera del repositorio.
- Validación estricta de datos (fechas imposibles, importes con formato español, valores vacíos).
- **16 pruebas** con JUnit 5 y H2 en memoria, que se ejecutan sin necesidad de MySQL.

## Funcionamiento

El programa:

1. Descarga (o lee de disco) el XML de contratos menores adjudicados por el Consejo de Transparencia y Protección de Datos de Andalucía (CTPDA), publicado en [datos.gob.es](https://datos.gob.es/es/catalogo/a01002820-contratos-menores-adjudicados-de-ctpda).
2. Lo recorre con **DOM** y convierte cada fila en un objeto `Contrato`.
3. Guarda los contratos en **MySQL / MariaDB** mediante **JDBC** (`mysql-connector-j`), dentro de una transacción.
4. Genera un **XML de salida sin la columna "TIPO CONTRATO"**, que se puede seguir abriendo con Excel o LibreOffice.

## Requisitos

- JDK 21
- Maven (incluido en IntelliJ IDEA y NetBeans)
- MySQL 8 o MariaDB 10.x arrancado

## Cómo ejecutarlo paso a paso

1. Instala lo necesario si aún no lo tienes: [JDK 21](https://adoptium.net/es/temurin/releases/?version=21), [Maven](https://maven.apache.org/download.cgi) y [MySQL 8](https://dev.mysql.com/downloads/mysql/). Comprueba que funcionan con `java -version` y `mvn -v`, y que el servidor MySQL está arrancado.
2. Descarga el proyecto (botón **Code → Download ZIP** y descomprímelo) o clónalo:

   ```bash
   git clone https://github.com/christiantorresdeveloper/contratos-xml-mysql.git
   cd contratos-xml-mysql
   ```

3. Copia `config.example.properties` como `config.properties` y cambia `CAMBIAR` por la contraseña de tu usuario de MySQL (y el usuario, si no es `root`). Este fichero no se sube a GitHub. La base de datos `contratos_junta` se crea sola.

   ```bash
   copy config.example.properties config.properties     # Windows
   cp config.example.properties config.properties       # Linux / macOS
   ```

4. Compila y ejecuta:

   ```bash
   mvn compile exec:java
   ```

   También puedes ejecutar desde el IDE la clase `contratos.Main`, con la carpeta del proyecto como directorio de trabajo.

5. El XML de salida queda en `salida/contratos-sin-tipo.xml` y los datos en la tabla `contratos_junta.contrato`.

Para trabajar sin conexión, pon en `xml.origen` la ruta de un fichero local, por ejemplo `src/test/resources/contratos-muestra.xml`.

## Pruebas

```bash
mvn test
```

Las pruebas usan una base de datos H2 en memoria (modo MySQL), así que no necesitan MySQL arrancado. Cubren:

| Caso | Resultado esperado |
|---|---|
| XML de muestra correcto | Se leen 8 contratos con sus fechas, importes y proveedores |
| Proveedores consultados = "-" | Se guarda `NULL` en la base de datos |
| Celda con texto dividido en varios `<Font>` | El texto se une correctamente |
| Fichero que no existe | `ContratoXmlException` "No existe el fichero" |
| XML mal formado | `ContratoXmlException` "El XML está mal formado" |
| Página HTML de error 404 en lugar del XML | Se rechaza |
| XML sin fila de cabecera | Se rechaza |
| Fecha imposible (31.02.2026) | La fila se descarta con un aviso; el resto se carga |
| Importe en formato español (1.234,56 €) | Se convierte a 1234.56 |
| XML de salida | No contiene "TIPO CONTRATO" y conserva las otras 7 columnas |
| Ejecutar el programa dos veces | No se duplican los datos |
| Un contrato sin NIF en mitad de la carga | Se deshace toda la transacción |
| Usuario o contraseña incorrectos | `SQLException` (código 1045 en MySQL) |

## Estructura

```
src/main/java/contratos/
├── Main.java                  Programa principal (pasos 1 a 4)
├── Configuracion.java         Lee config.properties
├── XmlContratos.java          Lectura DOM, eliminación de la columna y escritura con Transformer
├── Contrato.java              Datos de un contrato (record)
├── ContratoXmlException.java  Errores del XML
├── ConexionBD.java            Conexión JDBC
└── ContratoDAO.java           Crear tabla, insertar por lotes y contar
```

## Ejemplo de ejecución

```
1) Leyendo XML de: src/test/resources/contratos-muestra.xml
   Contratos leídos: 8
2) Guardando en la base de datos...
   Filas insertadas: 8 (total en la tabla: 8)
3) Generando XML sin la columna TIPO CONTRATO...
   Celdas eliminadas: 11. Fichero creado: salida/contratos-sin-tipo.xml
Proceso terminado correctamente.
```

## Decisiones técnicas

| Necesidad | Elegido | Alternativa descartada | Por qué |
|---|---|---|---|
| Leer el XML | DOM | SAX / StAX | Fichero pequeño que además hay que modificar y reescribir |
| Mapear a objetos | `record Contrato` + recorrido propio | JAXB | Todas las celdas se llaman `Cell`; el significado depende de la posición |
| Persistencia | JDBC | JPA / Hibernate | Una sola tabla; JDBC deja ver conexión, lotes y transacciones |
| Pruebas de BD | H2 en modo MySQL | MySQL real | Las pruebas se ejecutan en cualquier equipo y en CI |

## Fuente de datos

[Contratos menores adjudicados de CTPDA](https://www.juntadeandalucia.es/datosabiertos/portal/dataset/contratos-menores-adjudicados), portal de datos abiertos de la Junta de Andalucía (también en [datos.gob.es](https://datos.gob.es/es/catalogo/a01002820-contratos-menores-adjudicados-de-ctpda)). El fichero del 3.er trimestre de 2026 (`contratos-adjudicados-3t.xml`) sustituye a versiones anteriores que ya no están disponibles.
