package com.restlola.comandas.reporte;

import com.restlola.comandas.caja.Gasto;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;

/** Arma el Excel (.xlsx) de un reporte de ventas. Usa Apache POI. */
@Component
public class ExcelVentas {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] generar(ReporteRango r) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(libro);
            hojaResumen(libro, e, r);
            hojaPorDia(libro, e, r);
            hojaProductos(libro, e, r);
            hojaDiaSemana(libro, e, r);
            hojaProductosPorDia(libro, e, r);
            hojaGastos(libro, e, r);
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el Excel.", ex);
        }
    }

    // ---------------- Hojas ----------------

    private void hojaResumen(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Resumen");
        anchos(h, 32, 18);
        Row t = h.createRow(0);
        celda(t, 0, "La Lola · Reporte de ventas", e.titulo);
        h.addMergedRegion(new CellRangeAddress(0, 0, 0, 1));
        celda(h.createRow(1), 0, "Del " + r.getDesde().format(DIA) + " al " + r.getHasta().format(DIA)
                + " (" + r.getDias() + (r.getDias() == 1 ? " día)" : " días)"), e.subtitulo);

        int f = 3;
        f = fila(h, f, "Total vendido", r.getTotalVendido(), e, true);
        f = filaNumero(h, f, "Cuentas cobradas", r.getCuentas(), e);
        f = fila(h, f, "Ticket promedio", r.getTicketPromedio(), e, false);
        f = fila(h, f, "Promedio por día con ventas", r.getPromedioDiario(), e, false);
        f++;
        f = fila(h, f, "Efectivo", r.getEfectivo(), e, false);
        f = fila(h, f, "Yape", r.getYape(), e, false);
        f = fila(h, f, "Plin", r.getPlin(), e, false);
        f = fila(h, f, "Tarjeta", r.getTarjeta(), e, false);
        f++;
        f = fila(h, f, "Gastos de caja", r.getTotalGastos(), e, false);
        f = fila(h, f, "Vendido menos gastos", r.getNeto(), e, true);
        if (r.getMejorDia() != null) {
            f++;
            Row m = h.createRow(f);
            celda(m, 0, "Mejor día", e.texto);
            celda(m, 1, r.getMejorDia().getDiaSemana() + " " + r.getMejorDia().getFecha().format(DIA), e.texto);
        }
    }

    private void hojaPorDia(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Por día");
        anchos(h, 12, 12, 10, 14, 14, 14, 14, 14, 30, 10);
        encabezado(h, e, "Fecha", "Día", "Cuentas", "Vendido", "Efectivo", "Yape/Plin/Tarjeta", "Gastos",
                "Vendido - gastos", "Plato más vendido", "Cant.");
        int f = 1;
        for (VentaDia d : r.getPorDia()) {
            Row row = h.createRow(f++);
            Cell c = row.createCell(0);
            c.setCellValue(d.getFecha());
            c.setCellStyle(e.fecha);
            celda(row, 1, d.getDiaSemana(), e.texto);
            numero(row, 2, d.getCuentas(), e.entero);
            soles(row, 3, d.getTotal(), e.soles);
            soles(row, 4, d.getEfectivo(), e.soles);
            soles(row, 5, d.getDigital(), e.soles);
            soles(row, 6, d.getGastos(), e.soles);
            soles(row, 7, d.getNeto(), e.soles);
            celda(row, 8, d.getPlatoTop() != null ? d.getPlatoTop() : "", e.texto);
            if (d.getPlatoTop() != null) numero(row, 9, d.getPlatoTopCantidad(), e.entero);
        }
        // Fila de totales con fórmulas, para que Excel las recalcule si editan algo
        Row tot = h.createRow(f);
        celda(tot, 0, "Total", e.totalTexto);
        celda(tot, 1, "", e.totalTexto);
        int ultima = f;   // filas 2..ultima en notación de Excel
        formula(tot, 2, "SUM(C2:C" + ultima + ")", e.totalEntero);
        for (int col = 3; col <= 7; col++) {
            String letra = String.valueOf((char) ('A' + col));
            formula(tot, col, "SUM(" + letra + "2:" + letra + ultima + ")", e.totalSoles);
        }
        h.createFreezePane(0, 1);
        h.setAutoFilter(new CellRangeAddress(0, f - 1, 0, 9));
    }

    private void hojaProductos(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Productos");
        anchos(h, 8, 40, 12, 14);
        encabezado(h, e, "Puesto", "Producto", "Cantidad", "Vendido");
        int f = 1;
        for (ProductoVendidoDto p : r.getMasVendidos()) {
            Row row = h.createRow(f);
            numero(row, 0, f, e.entero);
            celda(row, 1, p.getProductoNombre(), e.texto);
            numero(row, 2, p.getCantidadVendida(), e.entero);
            soles(row, 3, p.getSubtotalGenerado(), e.soles);
            f++;
        }
        h.createFreezePane(0, 1);
        if (f > 1) h.setAutoFilter(new CellRangeAddress(0, f - 1, 0, 3));
    }

    private void hojaDiaSemana(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Por día de la semana");
        anchos(h, 14, 10, 8, 34, 12);
        encabezado(h, e, "Día", "Días con venta", "Puesto", "Plato", "Cantidad");
        int f = 1;
        for (PlatosDiaSemana d : r.getPorDiaSemana()) {
            int puesto = 1;
            for (ProductoVendidoDto p : d.getTop()) {
                Row row = h.createRow(f++);
                celda(row, 0, puesto == 1 ? d.getDia() : "", e.texto);
                if (puesto == 1) numero(row, 1, d.getVeces(), e.entero);
                numero(row, 2, puesto++, e.entero);
                celda(row, 3, p.getProductoNombre(), e.texto);
                numero(row, 4, p.getCantidadVendida(), e.entero);
            }
        }
        h.createFreezePane(0, 1);
    }

    private void hojaProductosPorDia(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Productos por día");
        anchos(h, 12, 12, 40, 12, 14);
        encabezado(h, e, "Fecha", "Día", "Producto", "Cantidad", "Vendido");
        int f = 1;
        for (VentaDia d : r.getPorDia()) {
            for (ProductoVendidoDto p : d.getProductos()) {
                Row row = h.createRow(f++);
                Cell c = row.createCell(0);
                c.setCellValue(d.getFecha());
                c.setCellStyle(e.fecha);
                celda(row, 1, d.getDiaSemana(), e.texto);
                celda(row, 2, p.getProductoNombre(), e.texto);
                numero(row, 3, p.getCantidadVendida(), e.entero);
                soles(row, 4, p.getSubtotalGenerado(), e.soles);
            }
        }
        h.createFreezePane(0, 1);
        if (f > 1) h.setAutoFilter(new CellRangeAddress(0, f - 1, 0, 4));
    }

    private void hojaGastos(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Gastos");
        anchos(h, 12, 44, 14, 20);
        encabezado(h, e, "Fecha", "Descripción", "Monto", "Registró");
        int f = 1;
        for (Gasto g : r.getGastos()) {
            Row row = h.createRow(f++);
            Cell c = row.createCell(0);
            c.setCellValue(g.getFecha());
            c.setCellStyle(e.fecha);
            celda(row, 1, g.getDescripcion(), e.texto);
            soles(row, 2, g.getMonto(), e.soles);
            celda(row, 3, g.getUsuario().getNombre(), e.texto);
        }
        if (f > 1) {
            Row tot = h.createRow(f);
            celda(tot, 0, "Total", e.totalTexto);
            celda(tot, 1, "", e.totalTexto);
            formula(tot, 2, "SUM(C2:C" + f + ")", e.totalSoles);
        }
        h.createFreezePane(0, 1);
    }

    // ---------------- Ayudas ----------------

    private static int fila(Sheet h, int f, String nombre, BigDecimal valor, Estilos e, boolean resaltar) {
        Row row = h.createRow(f);
        celda(row, 0, nombre, resaltar ? e.totalTexto : e.texto);
        soles(row, 1, valor, resaltar ? e.totalSoles : e.soles);
        return f + 1;
    }

    private static int filaNumero(Sheet h, int f, String nombre, long valor, Estilos e) {
        Row row = h.createRow(f);
        celda(row, 0, nombre, e.texto);
        numero(row, 1, valor, e.entero);
        return f + 1;
    }

    private static void encabezado(Sheet h, Estilos e, String... titulos) {
        Row row = h.createRow(0);
        row.setHeightInPoints(22);
        for (int i = 0; i < titulos.length; i++) {
            celda(row, i, titulos[i], e.encabezado);
        }
    }

    /** Anchos en caracteres (no se usa autoSize: en servidores sin fuentes falla). */
    private static void anchos(Sheet h, int... caracteres) {
        for (int i = 0; i < caracteres.length; i++) {
            h.setColumnWidth(i, caracteres[i] * 256 + 256);
        }
    }

    private static void celda(Row row, int col, String valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static void numero(Row row, int col, long valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static void soles(Row row, int col, BigDecimal valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor == null ? 0 : valor.doubleValue());
        c.setCellStyle(estilo);
    }

    private static void formula(Row row, int col, String formula, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellFormula(formula);
        c.setCellStyle(estilo);
    }

    /** Estilos con los colores de La Lola. */
    private static class Estilos {
        final CellStyle titulo, subtitulo, encabezado, texto, entero, soles, fecha, totalTexto, totalSoles, totalEntero;

        Estilos(XSSFWorkbook libro) {
            DataFormat formato = libro.createDataFormat();
            short fSoles = formato.getFormat("\"S/\" #,##0.00");
            short fEntero = formato.getFormat("0");
            short fFecha = formato.getFormat("dd/mm/yyyy");

            Font negrita = libro.createFont();
            negrita.setBold(true);
            Font grande = libro.createFont();
            grande.setBold(true);
            grande.setFontHeightInPoints((short) 16);
            Font gris = libro.createFont();
            gris.setItalic(true);
            gris.setColor(IndexedColors.GREY_50_PERCENT.getIndex());

            titulo = libro.createCellStyle();
            titulo.setFont(grande);
            subtitulo = libro.createCellStyle();
            subtitulo.setFont(gris);

            XSSFCellStyle cab = libro.createCellStyle();
            cab.setFont(negrita);
            cab.setFillForegroundColor(new XSSFColor(new byte[]{(byte) 0xff, (byte) 0x91, (byte) 0x4d}, null));
            cab.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            cab.setVerticalAlignment(VerticalAlignment.CENTER);
            cab.setBorderBottom(BorderStyle.THIN);
            encabezado = cab;

            texto = libro.createCellStyle();
            entero = libro.createCellStyle();
            entero.setDataFormat(fEntero);
            soles = libro.createCellStyle();
            soles.setDataFormat(fSoles);
            fecha = libro.createCellStyle();
            fecha.setDataFormat(fFecha);
            fecha.setAlignment(HorizontalAlignment.LEFT);

            XSSFColor crema = new XSSFColor(new byte[]{(byte) 0xff, (byte) 0xf2, (byte) 0xcc}, null);
            totalTexto = conFondo(libro, crema, negrita, (short) 0);
            totalSoles = conFondo(libro, crema, negrita, fSoles);
            totalEntero = conFondo(libro, crema, negrita, fEntero);
        }

        private static CellStyle conFondo(XSSFWorkbook libro, XSSFColor color, Font fuente, short formato) {
            XSSFCellStyle s = libro.createCellStyle();
            s.setFont(fuente);
            s.setFillForegroundColor(color);
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            s.setBorderTop(BorderStyle.THIN);
            if (formato != 0) s.setDataFormat(formato);
            return s;
        }
    }

    /** Nombre del archivo: ventas-2026-10-01-al-2026-10-31.xlsx */
    public static String nombreArchivo(ReporteRango r) {
        return r.getDesde().equals(r.getHasta())
                ? "ventas-" + r.getDesde() + ".xlsx"
                : "ventas-" + r.getDesde() + "-al-" + r.getHasta() + ".xlsx";
    }
}
