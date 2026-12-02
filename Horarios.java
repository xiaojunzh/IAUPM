import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Horas de salida de terminal y tiempos programados entre estaciones. */
final class Horarios {
    private Horarios() {}

    // Cada número indica los minutos entre dos paradas seguidas, en el orden de la línea.
    static final int[][] TIEMPOS = {
        {2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2},
        {1, 2, 2, 3, 2, 2, 1, 2, 2, 1, 1, 2},
        {2, 1, 2, 2, 2, 1, 2, 2}
    };
    static final int INICIO_SERVICIO = 5 * 60;
    // Cada bloque indica la primera salida, la última y cada cuántos minutos sale un tren.
    // Por ejemplo, 300 equivale a las 05:00.
    private static final List<Integer> SALIDAS_L1_L2 = salidas(new int[][] {
        {300, 600, 10}, {615, 870, 15}, {880, 1350, 10},
        {1365, 1425, 15}, {1435, 1435, 1}
    });
    private static final List<Integer> SALIDAS_L3 = salidas(new int[][] {
        {300, 1425, 15}, {1435, 1435, 1}
    });

    private static List<Integer> salidas(int[][] bloques) {
        List<Integer> horas = new ArrayList<>();
        for (int[] bloque : bloques) {
            for (int minuto = bloque[0]; minuto <= bloque[1]; minuto += bloque[2]) {
                horas.add(minuto);
            }
        }
        return List.copyOf(horas);
    }

    static int espera(int linea, int desfase, int minutoActual) {
        List<Integer> salidas = linea == 2 ? SALIDAS_L3 : SALIDAS_L1_L2;
        // Restamos el desfase para buscar en el horario de la terminal.
        int indice = Collections.binarySearch(salidas, minutoActual - desfase);
        // Si no coincide con una salida, el punto de inserción indica el siguiente tren.
        if (indice < 0) indice = -indice - 1;
        // Al final de la lista ya no quedan salidas para ese andén y sentido.
        if (indice == salidas.size()) return -1;
        return salidas.get(indice) + desfase - minutoActual;
    }

}
