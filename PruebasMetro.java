import java.time.LocalTime;
import java.util.List;

/** Pruebas ejecutables sin JUnit ni interfaz gráfica. */
public final class PruebasMetro {
    private PruebasMetro() {}

    public static void main(String[] args) {
        Metro metro = new Metro();
        verificar(metro.nombresEstaciones().length == 38, "Número de estaciones");

        // Comprobamos los tiempos y que aparezcan las paradas intermedias del viaje.
        Metro.Ruta ida = ruta(metro, "Central", "Metalúrgicos", "08:00");
        verificar(ida.minutos() == 22 && ida.espera() == 12 && ida.caminata() == 2
                && ida.transbordos() == 1, "Duración y desglose con transbordo");
        verificar(paradas(ida).equals(List.of("Central", "Cuauhtémoc", "Del Golfo",
                "Félix U. Gómez", "Félix U. Gómez", "Metalúrgicos")),
                "Paradas intermedias y cambio de línea");
        verificar(ida.estados().get(3).linea() == 0 && ida.estados().get(4).linea() == 2,
                "Andenes del transbordo");

        Metro.Ruta vuelta = ruta(metro, "Metalúrgicos", "Central", "08:00");
        verificar(paradas(vuelta).equals(List.of("Metalúrgicos", "Félix U. Gómez", "Félix U. Gómez", "Del Golfo", "Cuauhtémoc", "Central")), "Orden de la ruta inversa");

        Metro.Ruta primera = ruta(metro, "Santiago Tapia", "San Nicolás", "05:01");
        verificar(primera.minutos() == 2 && primera.espera() == 0, "Embarque sin espera");
        Metro.Ruta franja = ruta(metro, "Sendero", "Santiago Tapia", "10:01");
        verificar(franja.minutos() == 15 && franja.espera() == 14, "Cambio de frecuencia");

        // Un tren puede llegar después de medianoche aunque saliera el día anterior.
        Metro.Ruta nocturna = ruta(metro, "Lerdo de Tejada", "Exposición", "00:29");
        verificar(nocturna.minutos() == 2 && nocturna.llegada() % 1440 == 31,
                "Último tren después de medianoche");
        verificar(metro.buscar("Talleres", "Exposición", LocalTime.of(23, 56)).isEmpty(),
                "Sin trenes tras la última salida");
        Metro.Ruta misma = ruta(metro, "Central", "Central", "08:00");
        verificar(misma.minutos() == 0 && paradas(misma).equals(List.of("Central")),
                "Origen igual al destino");

        System.out.println("Todas las pruebas de Metro han pasado.");
    }

    private static Metro.Ruta ruta(Metro metro, String origen, String destino, String hora) {
        return metro.buscar(origen, destino, LocalTime.parse(hora)).orElseThrow(
                () -> new AssertionError("No se encontró el trayecto " + origen + " → " + destino));
    }

    private static List<String> paradas(Metro.Ruta ruta) {
        return ruta.estados().stream().map(Metro.Estado::estacion).toList();
    }

    private static void verificar(boolean condicion, String caso) {
        if (!condicion) throw new AssertionError(caso);
    }
}
