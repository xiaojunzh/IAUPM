import java.time.LocalTime;
import java.util.*;

/** Red de metro y búsqueda A* dependiente de la hora de salida. */
public final class Metro {
    // Una estación de transbordo tiene un estado distinto para cada línea.
    record Estado(String estacion, int linea) {}
    // Una conexión de tren puede cubrir varias paradas sin cambiar de vagón.
    record Arista(Estado destino, int minutos, int desfase, boolean transbordo) {}
    record Entrada(Estado estado, int g, int f) {}
    record Paso(Estado origen, Arista arista, int espera) {}
    record Ruta(List<Paso> pasos, List<Estado> estados, int minutos, int llegada) {
        long transbordos() {
            return pasos.stream().filter(p -> p.arista().transbordo()).count();
        }

        int espera() {
            return pasos.stream().mapToInt(Paso::espera).sum();
        }

        int caminata() {
            return pasos.stream().filter(p -> p.arista().transbordo())
                    .mapToInt(p -> p.arista().minutos()).sum();
        }
    }

    static final String[][] LINEAS = {
        {"Talleres", "San Bernabé", "Unidad Modelo", "Aztlán", "Penitenciaría",
         "Alfonso Reyes", "Mitras", "Simón Bolívar", "Hospital", "Edison", "Central",
         "Cuauhtémoc", "Del Golfo", "Félix U. Gómez", "Parque Fundidora", "Y Griega",
         "Eloy Cavazos", "Lerdo de Tejada", "Exposición"},
        {"Sendero", "Santiago Tapia", "San Nicolás", "Anáhuac", "Universidad",
         "Niños Héroes", "Regina", "General Anaya", "Cuauhtémoc", "Alameda",
         "Fundadores", "Padre Mier", "General Ignacio Zaragoza"},
        {"General Ignacio Zaragoza", "Santa Lucía", "Colonia Obrera", "Félix U. Gómez",
         "Metalúrgicos", "Colonia Moderna", "Ruiz Cortines", "Los Ángeles",
         "Hospital Metropolitano"}
    };
    private static final int MINUTOS_TRANSBORDO = 2;

    private final Map<Estado, List<Arista>> red = new LinkedHashMap<>();
    private final Map<String, List<Estado>> estaciones = new TreeMap<>(
            java.text.Collator.getInstance(Locale.forLanguageTag("es")));
    private final Map<String, Set<String>> vecinosFisicos = new HashMap<>();

    Metro() {
        for (int linea = 0; linea < LINEAS.length; linea++) {
            String[] nombres = LINEAS[linea];
            for (int i = 0; i < nombres.length; i++) {
                Estado estado = new Estado(nombres[i], linea);
                red.put(estado, new ArrayList<>());
                estaciones.computeIfAbsent(nombres[i], nombre -> new ArrayList<>()).add(estado);
                vecinosFisicos.computeIfAbsent(nombres[i], nombre -> new LinkedHashSet<>());
                if (i > 0) {
                    vecinosFisicos.get(nombres[i - 1]).add(nombres[i]);
                    vecinosFisicos.get(nombres[i]).add(nombres[i - 1]);
                }
            }
            conectarServicios(linea);
        }
        for (List<Estado> andenes : estaciones.values()) {
            if (andenes.size() == 2) {
                Estado a = andenes.get(0);
                Estado b = andenes.get(1);
                red.get(a).add(new Arista(b, MINUTOS_TRANSBORDO, 0, true));
                red.get(b).add(new Arista(a, MINUTOS_TRANSBORDO, 0, true));
            }
        }
    }

    private void conectarServicios(int linea) {
        String[] nombres = LINEAS[linea];
        // Con los minutos acumulados podemos sacar el tiempo entre dos paradas
        // y saber cuándo pasa por ellas un tren que salió de la terminal.
        int[] acumulado = new int[nombres.length];
        for (int i = 1; i < nombres.length; i++) {
            acumulado[i] = acumulado[i - 1] + Horarios.TIEMPOS[linea][i - 1];
        }
        int duracion = acumulado[nombres.length - 1];
        for (int i = 0; i < nombres.length; i++) {
            Estado origen = new Estado(nombres[i], linea);
            for (int j = 0; j < nombres.length; j++) {
                if (i == j) continue;
                // La terminal de partida depende del sentido. Para L1 se usa el
                // mismo horario de salida en ambos sentidos.
                int desfase = i < j ? acumulado[i] : duracion - acumulado[i];
                int viaje = Math.abs(acumulado[j] - acumulado[i]);
                red.get(origen).add(new Arista(new Estado(nombres[j], linea),
                        viaje, desfase, false));
            }
        }
    }

    // Cada salto físico cuesta al menos un minuto. Ignorar los cambios de línea
    // da una cota inferior, calculada por búsqueda en anchura desde el destino.
    private Map<String, Integer> heuristica(String destino) {
        Map<String, Integer> saltos = new HashMap<>();
        Deque<String> pendientes = new ArrayDeque<>();
        saltos.put(destino, 0);
        pendientes.add(destino);
        while (!pendientes.isEmpty()) {
            String actual = pendientes.remove();
            for (String vecino : vecinosFisicos.get(actual)) {
                if (saltos.putIfAbsent(vecino, saltos.get(actual) + 1) == null) {
                    pendientes.add(vecino);
                }
            }
        }
        return saltos;
    }

    String[] nombresEstaciones() {
        return estaciones.keySet().toArray(String[]::new);
    }

    Optional<Ruta> buscar(String origen, String destino, LocalTime hora) {
        if (!estaciones.containsKey(origen) || !estaciones.containsKey(destino)) {
            throw new IllegalArgumentException("Estación desconocida");
        }
        int salida = hora.getHour() * 60 + hora.getMinute();
        // De 00:00 a 04:59 se consultan los últimos servicios del día anterior.
        if (salida < Horarios.INICIO_SERVICIO) salida += 24 * 60;
        Map<String, Integer> h = heuristica(destino);
        Map<Estado, Integer> mejorG = new HashMap<>();
        Map<Estado, Paso> anterior = new HashMap<>();
        // A* da prioridad al menor f = g + h. Aquí g incluye viaje, espera y transbordos.
        PriorityQueue<Entrada> abiertos = new PriorityQueue<>(
                Comparator.comparingInt(Entrada::f).thenComparingInt(Entrada::g));
        // Si el origen tiene varias líneas, podemos empezar en cualquiera de sus andenes.
        for (Estado inicio : estaciones.get(origen)) {
            mejorG.put(inicio, 0);
            abiertos.add(new Entrada(inicio, 0, h.getOrDefault(origen, 0)));
        }

        while (!abiertos.isEmpty()) {
            Entrada actual = abiertos.remove();
            // La cola puede guardar una opción anterior que ya hemos mejorado.
            if (actual.g() != mejorG.get(actual.estado())) continue;
            if (actual.estado().estacion().equals(destino)) {
                return Optional.of(reconstruir(actual, anterior, salida));
            }
            for (Arista arista : red.get(actual.estado())) {
                Estado siguiente = arista.destino();
                int espera = arista.transbordo() ? 0 : Horarios.espera(
                        siguiente.linea(), arista.desfase(), salida + actual.g());
                if (espera < 0) continue;
                int nuevoG = actual.g() + espera + arista.minutos();
                if (nuevoG < mejorG.getOrDefault(siguiente, Integer.MAX_VALUE)) {
                    mejorG.put(siguiente, nuevoG);
                    anterior.put(siguiente, new Paso(actual.estado(), arista, espera));
                    abiertos.add(new Entrada(siguiente, nuevoG,
                            nuevoG + h.getOrDefault(siguiente.estacion(), 0)));
                }
            }
        }
        return Optional.empty();
    }

    private static Ruta reconstruir(Entrada llegada, Map<Estado, Paso> anterior, int salida) {
        Deque<Paso> pasos = new ArrayDeque<>();
        Estado inicio = llegada.estado();
        while (anterior.containsKey(inicio)) {
            Paso paso = anterior.get(inicio);
            pasos.addFirst(paso);
            inicio = paso.origen();
        }

        // Una conexión de tren puede abarcar todo un trayecto. Recuperamos aquí
        // las paradas intermedias para enseñarlas en el listado y en el plano.
        List<Estado> recorrido = new ArrayList<>();
        recorrido.add(inicio);
        for (Paso paso : pasos) {
            Estado destino = paso.arista().destino();
            if (paso.arista().transbordo()) {
                recorrido.add(destino);
                continue;
            }
            List<String> nombres = Arrays.asList(LINEAS[destino.linea()]);
            int desde = nombres.indexOf(paso.origen().estacion());
            int hasta = nombres.indexOf(destino.estacion());
            int direccion = Integer.compare(hasta, desde);
            for (int i = desde + direccion; i != hasta + direccion; i += direccion) {
                recorrido.add(new Estado(nombres.get(i), destino.linea()));
            }
        }
        return new Ruta(List.copyOf(pasos), List.copyOf(recorrido),
                llegada.g(), salida + llegada.g());
    }

}
