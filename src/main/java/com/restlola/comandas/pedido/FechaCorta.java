package com.restlola.comandas.pedido;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Fechas cortas para las pantallas: "Hoy", "Ayer", "lun 9 nov" y horas como "1:35 pm". */
public final class FechaCorta {

    private static final String[] DIAS = {"lun", "mar", "mié", "jue", "vie", "sáb", "dom"};
    private static final String[] MESES = {"ene", "feb", "mar", "abr", "may", "jun",
                                           "jul", "ago", "set", "oct", "nov", "dic"};

    private FechaCorta() {
    }

    /** "Hoy", "Ayer", "lun 9 nov" (y el año si no es este). */
    public static String dia(LocalDate fecha) {
        LocalDate hoy = LocalDate.now();
        if (fecha.equals(hoy)) return "Hoy";
        if (fecha.equals(hoy.minusDays(1))) return "Ayer";
        String texto = DIAS[fecha.getDayOfWeek().getValue() - 1] + " " + fecha.getDayOfMonth() + " "
                + MESES[fecha.getMonthValue() - 1];
        return fecha.getYear() == hoy.getYear() ? texto : texto + " " + fecha.getYear();
    }

    /** "1:35 pm". */
    public static String hora(LocalDateTime momento) {
        int h = momento.getHour() % 12;
        return (h == 0 ? 12 : h) + ":" + String.format("%02d", momento.getMinute())
                + (momento.getHour() < 12 ? " am" : " pm");
    }

    /** "Hoy 1:35 pm", "Ayer 8:10 pm", "lun 9 nov 12:30 pm". */
    public static String diaYHora(LocalDateTime momento) {
        return dia(momento.toLocalDate()) + " " + hora(momento);
    }
}
