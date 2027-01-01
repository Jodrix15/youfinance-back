package com.example.finanzas.service.impl;

import com.example.finanzas.model.enums.MonedaEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lee extractos CSV de distintos bancos. No hay un formato común, así que se
 * deducen la codificación, el separador, la fila de cabecera, el orden de la
 * fecha y el separador decimal. Ante la duda no se inventa nada: la línea se
 * deja fuera y se avisa.
 */
final class LectorCsv {

    /** @param deHucha el banco la da como línea de una hucha y no de la cuenta. */
    record Movimiento(int linea, LocalDate fecha, String descripcion, BigDecimal importe, boolean deHucha) {
    }

    record Lectura(List<Movimiento> movimientos, List<String> avisos) {
    }

    private record Fila(int linea, List<String> celdas) {
        String celda(int i) {
            return i >= 0 && i < celdas.size() ? celdas.get(i).trim() : "";
        }

        boolean vacia() {
            return celdas.stream().allMatch(String::isBlank);
        }
    }

    private static final int MAX_LINEAS = 5000;
    private static final int MAX_DESCRIPCION = 255;
    /** Los bancos suelen poner titular, IBAN y saldo antes de la tabla. */
    private static final int FILAS_BUSCANDO_CABECERA = 40;

    // Nombres de columna ya normalizados, por orden de preferencia.
    private static final List<String> FECHA = List.of(
            "fecha operacion", "fecha de operacion", "f operacion", "fecha de la operacion", "fecha",
            "fecha movimiento", "fecha contable", "f contable", "fecha de inicio", "fecha transaccion",
            "data operacio", "data", "booking date", "started date", "transaction date", "date",
            "fecha de finalizacion", "completed date", "fecha valor", "f valor", "data valor", "value date");
    private static final List<String> IMPORTE = List.of(
            "importe", "importe operacion", "importe movimiento", "cantidad", "monto", "import", "amount");
    private static final List<String> CARGO = List.of(
            "cargo", "cargos", "debe", "adeudo", "adeudos", "retirada", "retiradas", "gasto", "gastos",
            "debit", "paid out", "money out");
    private static final List<String> ABONO = List.of(
            "abono", "abonos", "haber", "ingreso", "ingresos", "deposito", "depositos",
            "credit", "paid in", "money in");
    private static final List<String> COMISION = List.of("comision", "fee");
    /** Trade Republic da los intereses en bruto y lo retenido aquí, con su signo. */
    private static final List<String> RETENCION = List.of("tax");
    private static final List<String> MONEDA = List.of("divisa", "moneda", "currency");
    private static final List<String> ESTADO = List.of("estado", "state", "status");
    private static final Set<String> ESTADOS_VALIDOS = Set.of(
            "", "completed", "completado", "completada", "contabilizado", "liquidado", "booked", "finalizado");
    /** Revolut dice aquí si la línea es de la cuenta («Actual») o de una hucha («Ahorros»). */
    private static final List<String> PRODUCTO = List.of("producto", "product");
    private static final Set<String> PRODUCTOS_DE_HUCHA = Set.of("ahorros", "ahorro", "savings", "pocket", "pockets");
    /** Se juntan, sin repetir, las que haya. */
    private static final List<String> DESCRIPCION = List.of(
            "comercio", "partner name", "payee", "beneficiario", "concepto", "concepte", "descripcion",
            "descripcio", "description", "movimiento", "detalle", "mas datos", "payment reference",
            "referencia de pago", "observaciones");

    private static final Pattern FECHA_ISO = Pattern.compile("(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?:[T ].*)?");
    private static final Pattern FECHA_CORTA = Pattern.compile("(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})(?: .*)?");

    private LectorCsv() {
    }

    static Lectura leer(byte[] archivo, MonedaEnum moneda) {
        String texto = decodificar(archivo);
        if (texto.isBlank()) {
            throw new IllegalArgumentException("El archivo está vacío");
        }
        if (texto.startsWith("PK") || texto.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("El archivo no es un CSV. Si es un Excel, guárdalo antes como CSV.");
        }

        Tabla tabla = buscarTabla(texto);
        List<Fila> datos = tabla.filas().stream().filter(f -> !f.vacia()).toList();
        if (datos.size() > MAX_LINEAS) {
            throw new IllegalArgumentException("El archivo tiene más de " + MAX_LINEAS + " líneas. Divídelo por fechas.");
        }
        return interpretar(tabla.columnas(), datos, moneda);
    }

    // ── Archivo → filas ──────────────────────────────────────────────────────

    private static String decodificar(byte[] b) {
        if (b.length >= 2 && ((b[0] == (byte) 0xFF && b[1] == (byte) 0xFE) || (b[0] == (byte) 0xFE && b[1] == (byte) 0xFF))) {
            return new String(b, StandardCharsets.UTF_16);
        }
        String texto;
        try {
            // decode() de un decoder nuevo falla con bytes inválidos en vez de sustituirlos.
            texto = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            texto = new String(b, Charset.forName("windows-1252"));
        }
        return texto.startsWith("\uFEFF") ? texto.substring(1) : texto;
    }

    private record Tabla(Columnas columnas, List<Fila> filas) {
    }

    private static Tabla buscarTabla(String texto) {
        List<String> cabeceraProbable = List.of();
        for (char separador : new char[]{';', ',', '\t', '|'}) {
            List<Fila> filas = trocear(texto, separador);
            for (int i = 0; i < Math.min(filas.size(), FILAS_BUSCANDO_CABECERA); i++) {
                Columnas columnas = Columnas.de(filas.get(i));
                if (columnas != null) {
                    return new Tabla(columnas, filas.subList(i + 1, filas.size()));
                }
                if (filas.get(i).celdas().size() > cabeceraProbable.size()) {
                    cabeceraProbable = filas.get(i).celdas();
                }
            }
        }
        String vistas = String.join(", ", cabeceraProbable.stream().map(String::trim).filter(c -> !c.isEmpty()).toList());
        throw new IllegalArgumentException("No encuentro las columnas de fecha e importe en el archivo."
                + (vistas.isEmpty() ? "" : " Lo que he leído: " + recortar(vistas, 200)));
    }

    /** CSV con comillas: el separador y los saltos de línea dentro de ellas son texto. */
    private static List<Fila> trocear(String texto, char separador) {
        List<Fila> filas = new ArrayList<>();
        List<String> celdas = new ArrayList<>();
        StringBuilder celda = new StringBuilder();
        boolean entreComillas = false;
        int linea = 1;
        int inicio = 1;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (c == '\n') {
                linea++;
            }
            if (entreComillas) {
                if (c != '"') {
                    celda.append(c);
                } else if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                    celda.append('"');
                    i++;
                } else {
                    entreComillas = false;
                }
            } else if (c == '"' && celda.toString().isBlank()) {
                celda.setLength(0);
                entreComillas = true;
            } else if (c == separador) {
                celdas.add(celda.toString());
                celda.setLength(0);
            } else if (c == '\n') {
                celdas.add(celda.toString());
                celda.setLength(0);
                filas.add(new Fila(inicio, celdas));
                celdas = new ArrayList<>();
                inicio = linea;
            } else if (c != '\r') {
                celda.append(c);
            }
        }
        if (!celdas.isEmpty() || !celda.isEmpty()) {
            celdas.add(celda.toString());
            filas.add(new Fila(inicio, celdas));
        }
        return filas;
    }

    // ── Columnas ─────────────────────────────────────────────────────────────

    private record Columnas(int fecha, int importe, int cargo, int abono, int comision, int retencion, int moneda, int estado,
                            int producto, List<Integer> descripcion) {

        static Columnas de(Fila fila) {
            List<String> nombres = fila.celdas().stream().map(LectorCsv::normalizar).toList();
            int fecha = primera(nombres, FECHA);
            int importe = primera(nombres, IMPORTE);
            int cargo = importe >= 0 ? -1 : primera(nombres, CARGO);
            int abono = importe >= 0 ? -1 : primera(nombres, ABONO);
            if (fecha < 0 || (importe < 0 && (cargo < 0 || abono < 0))) {
                return null;
            }
            List<Integer> descripcion = DESCRIPCION.stream().map(nombres::indexOf).filter(i -> i >= 0).toList();
            return new Columnas(fecha, importe, cargo, abono, primera(nombres, COMISION),
                    primera(nombres, RETENCION), primera(nombres, MONEDA), primera(nombres, ESTADO),
                    primera(nombres, PRODUCTO), descripcion);
        }

        private static int primera(List<String> nombres, List<String> candidatos) {
            return candidatos.stream().map(nombres::indexOf).filter(i -> i >= 0).findFirst().orElse(-1);
        }
    }

    /** "Fecha operación" → "fecha operacion"; "Importe (EUR)" e "Importe €" → "importe". */
    private static String normalizar(String nombre) {
        return Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\(.*?\\)|€", " ")
                .replaceAll("[^a-z0-9]+", " ")
                .replaceAll(" (eur|euros)$", "")
                .trim();
    }

    // ── Filas → movimientos ──────────────────────────────────────────────────

    private static Lectura interpretar(Columnas col, List<Fila> datos, MonedaEnum moneda) {
        boolean mesPrimero = mesPrimero(datos, col.fecha());
        List<String> importes = new ArrayList<>();
        for (Fila f : datos) {
            for (int i : new int[]{col.importe(), col.cargo(), col.abono(), col.comision(), col.retencion()}) {
                importes.add(limpiar(f.celda(i)));
            }
        }
        char decimal = separadorDecimal(importes);

        List<Movimiento> movimientos = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        for (Fila f : datos) {
            String estado = f.celda(col.estado());
            String divisa = f.celda(col.moneda());
            LocalDate fecha = fecha(f.celda(col.fecha()), mesPrimero);
            BigDecimal importe = importe(f, col, decimal);
            if (fecha == null || importe == null) {
                avisos.add("Línea " + f.linea() + ": no se entiende " + (fecha == null ? "la fecha" : "el importe") + ".");
            } else if (!ESTADOS_VALIDOS.contains(normalizar(estado))) {
                avisos.add("Línea " + f.linea() + ": fuera por su estado, «" + recortar(estado, 40) + "».");
            } else if (!divisa.isEmpty() && !divisa.equalsIgnoreCase(moneda.name()) && !divisa.equals(moneda.getSimbolo())) {
                avisos.add("Línea " + f.linea() + ": está en otra moneda, " + recortar(divisa, 10) + ".");
            } else if (importe.signum() == 0) {
                avisos.add("Línea " + f.linea() + ": el importe es cero.");
            } else {
                movimientos.add(new Movimiento(f.linea(), fecha, descripcion(f, col), importe,
                        PRODUCTOS_DE_HUCHA.contains(normalizar(f.celda(col.producto())))));
            }
        }
        return new Lectura(movimientos, avisos);
    }

    private static String descripcion(Fila f, Columnas col) {
        List<String> partes = new ArrayList<>();
        for (int i : col.descripcion()) {
            String parte = f.celda(i).replaceAll("\\s+", " ");
            if (!parte.isEmpty() && partes.stream().noneMatch(p -> p.equalsIgnoreCase(parte))) {
                partes.add(parte);
            }
        }
        return recortar(String.join(" · ", partes), MAX_DESCRIPCION);
    }

    private static BigDecimal importe(Fila f, Columnas col, char decimal) {
        BigDecimal importe;
        if (col.importe() >= 0) {
            importe = numero(limpiar(f.celda(col.importe())), decimal);
        } else {
            String cargo = limpiar(f.celda(col.cargo()));
            String abono = limpiar(f.celda(col.abono()));
            if (cargo.isEmpty() && abono.isEmpty()) {
                return null;
            }
            BigDecimal sale = cargo.isEmpty() ? BigDecimal.ZERO : numero(cargo, decimal);
            BigDecimal entra = abono.isEmpty() ? BigDecimal.ZERO : numero(abono, decimal);
            importe = sale == null || entra == null ? null : entra.abs().subtract(sale.abs());
        }
        // La comisión va aparte del importe (Revolut), pero también sale de la cuenta.
        String textoComision = limpiar(f.celda(col.comision()));
        if (importe != null && !textoComision.isEmpty()) {
            BigDecimal comision = numero(textoComision, decimal);
            if (comision == null) {
                return null;
            }
            importe = importe.subtract(comision.abs());
        }
        // Negativa si la retienen y positiva si la devuelven: se suma tal cual.
        String textoRetencion = limpiar(f.celda(col.retencion()));
        if (importe != null && !textoRetencion.isEmpty()) {
            BigDecimal retencion = numero(textoRetencion, decimal);
            if (retencion == null) {
                return null;
            }
            importe = importe.add(retencion);
        }
        return importe == null ? null : importe.setScale(2, RoundingMode.HALF_UP);
    }

    // ── Fechas ───────────────────────────────────────────────────────────────

    /** Día primero salvo que alguna fecha del archivo solo tenga sentido al revés (12/31/2026). */
    private static boolean mesPrimero(List<Fila> datos, int columna) {
        boolean alReves = false;
        for (Fila f : datos) {
            Matcher m = FECHA_CORTA.matcher(f.celda(columna));
            if (m.matches()) {
                if (Integer.parseInt(m.group(1)) > 12) {
                    return false;
                }
                alReves |= Integer.parseInt(m.group(2)) > 12;
            }
        }
        return alReves;
    }

    private static LocalDate fecha(String texto, boolean mesPrimero) {
        try {
            Matcher iso = FECHA_ISO.matcher(texto);
            if (iso.matches()) {
                return LocalDate.of(Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)),
                        Integer.parseInt(iso.group(3)));
            }
            Matcher corta = FECHA_CORTA.matcher(texto);
            if (!corta.matches()) {
                return null;
            }
            int primero = Integer.parseInt(corta.group(1));
            int segundo = Integer.parseInt(corta.group(2));
            int anio = Integer.parseInt(corta.group(3));
            return LocalDate.of(anio < 100 ? 2000 + anio : anio,
                    mesPrimero ? primero : segundo, mesPrimero ? segundo : primero);
        } catch (DateTimeException e) {
            return null;
        }
    }

    // ── Importes ─────────────────────────────────────────────────────────────

    /** Quita moneda y espacios y deja el signo delante: "1.234,50- €" → "-1.234,50". */
    private static String limpiar(String texto) {
        String t = texto.replace('\u2212', '-').replaceAll("(?i)eur|usd|gbp|[€$£'\\s\\u00A0\\u202F]", "");
        boolean negativo = t.startsWith("-") || t.endsWith("-") || (t.startsWith("(") && t.endsWith(")"));
        t = t.replaceAll("^[-+(]|[-+)]$", "");
        return negativo ? "-" + t : t;
    }

    /**
     * Con todos los importes a la vista: "1.234" puede ser mil doscientos o uno
     * con tres decimales, pero otro importe del mismo archivo suele aclararlo.
     */
    private static char separadorDecimal(List<String> importes) {
        for (String t : importes) {
            int coma = t.lastIndexOf(',');
            int punto = t.lastIndexOf('.');
            if (coma >= 0 && punto >= 0) {
                return coma > punto ? ',' : '.';
            }
            int ultimo = Math.max(coma, punto);
            if (ultimo >= 0 && t.length() - ultimo - 1 != 3) {
                return t.charAt(ultimo);
            }
        }
        return ',';
    }

    private static BigDecimal numero(String texto, char decimal) {
        String miles = decimal == ',' ? "\\." : ",";
        String dec = decimal == ',' ? "," : "\\.";
        if (!texto.matches("-?(\\d+|\\d{1,3}(" + miles + "\\d{3})+)(" + dec + "\\d+)?")) {
            return null;
        }
        return new BigDecimal(texto.replaceAll(miles, "").replace(',', '.'));
    }

    private static String recortar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
