import java.awt.*;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import java.util.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** Interfaz Swing del planificador para Java 17 o posterior. */
public final class Metrorrey {
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private final Metro metro = new Metro();

    private static final Color[] COLORES = {
        new Color(0xbc7908), new Color(0x208449), new Color(0xc73f2b)
    };

    private static String horaTexto(int minuto) {
        return LocalTime.ofSecondOfDay((minuto % 1440) * 60L).format(FORMATO_HORA);
    }

    private static String texto(Metro.Ruta ruta) {
        if (ruta.pasos().isEmpty()) return "Ya estás en " + ruta.estados().get(0).estacion() + ".";
        StringBuilder texto = new StringBuilder();
        texto.append("Llegada ").append(horaTexto(ruta.llegada()))
             .append("\nEn tren: ").append(ruta.minutos() - ruta.espera() - ruta.caminata())
             .append(" min\nEspera: ").append(ruta.espera())
             .append(" min\nCaminata: ").append(ruta.caminata()).append(" min\n");
        texto.append("\nParadas del recorrido\n");
        Metro.Estado anterior = null;
        for (Metro.Estado estado : ruta.estados()) {
            // Mostramos el cambio de línea en la misma fila de la estación.
            if (anterior != null && anterior.estacion().equals(estado.estacion())) {
                texto.append(" · Transbordo a L").append(estado.linea() + 1);
            } else {
                if (anterior != null) texto.append('\n');
                texto.append("• ").append(estado.estacion()).append(" · L")
                     .append(estado.linea() + 1);
            }
            anterior = estado;
        }
        texto.append("\n\nHorarios y transbordos\n");
        int minuto = ruta.llegada() - ruta.minutos();
        for (Metro.Paso paso : ruta.pasos()) {
            Metro.Arista arista = paso.arista();
            Metro.Estado destino = arista.destino();
            if (arista.transbordo()) {
                texto.append("\n").append(paso.origen().estacion())
                     .append("\nCamina a L").append(destino.linea() + 1)
                     .append(" · ").append(arista.minutos()).append(" min\n");
            } else {
                texto.append("\n").append(horaTexto(minuto + paso.espera())).append(" · L")
                     .append(destino.linea() + 1).append(" · Espera ").append(paso.espera())
                     .append(" min\n").append(paso.origen().estacion())
                     .append(" → ").append(destino.estacion()).append("\n");
            }
            minuto += paso.espera() + arista.minutos();
        }
        return texto.toString();
    }

    private void mostrar(BufferedImage imagen) {
        JFrame ventana = new JFrame("Metrorrey · Planificador de rutas");
        ventana.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel principal = new JPanel(new BorderLayout(12, 12));
        principal.setBorder(new EmptyBorder(16, 16, 16, 16));
        String[] nombres = metro.nombresEstaciones();
        JComboBox<String> origen = new JComboBox<>(nombres);
        JComboBox<String> destino = new JComboBox<>(nombres);
        origen.setSelectedItem("Central");
        destino.setSelectedItem("Metalúrgicos");
        JButton calcular = new JButton("Calcular ruta");
        JPanel controles = new JPanel(new FlowLayout(FlowLayout.LEADING, 10, 2));
        controles.add(new JLabel("Origen"));
        controles.add(origen);
        controles.add(new JLabel("Destino"));
        controles.add(destino);
        JTextField hora = new JTextField("08:00", 5);
        hora.setToolTipText("Hora local de Monterrey, en formato de 24 horas");
        controles.add(new JLabel("Hora local (HH:mm)"));
        controles.add(hora);
        controles.add(calcular);
        JButton invertir = new JButton("Invertir ruta");
        invertir.setToolTipText("Intercambia las estaciones y recalcula con la misma hora");
        invertir.addActionListener(evento -> {
            // Guardamos el origen antes de intercambiar los desplegables.
            Object origenAnterior = origen.getSelectedItem();
            origen.setSelectedItem(destino.getSelectedItem());
            destino.setSelectedItem(origenAnterior);
            calcular.doClick(0);
        });
        controles.add(invertir);
        principal.add(controles, BorderLayout.NORTH);

        Mapa mapa = new Mapa(imagen);
        JPanel panelMapa = new JPanel(new BorderLayout(0, 6));
        JPanel leyenda = new JPanel(new FlowLayout(FlowLayout.CENTER, 24, 4));
        for (int i = 0; i < COLORES.length; i++) {
            JLabel linea = new JLabel("● Línea " + (i + 1));
            linea.setForeground(COLORES[i]);
            leyenda.add(linea);
        }
        leyenda.add(new JLabel("O Origen   D Destino   T Transbordo"));
        panelMapa.add(mapa);
        panelMapa.add(leyenda, BorderLayout.SOUTH);
        principal.add(panelMapa);

        JLabel resumen = new JLabel();
        resumen.setFont(resumen.getFont().deriveFont(Font.BOLD, 16f));
        JTextArea itinerario = new JTextArea();
        itinerario.setEditable(false);
        itinerario.setLineWrap(true);
        itinerario.setWrapStyleWord(true);
        JScrollPane desplazamiento = new JScrollPane(itinerario);
        JPanel resultado = new JPanel(new BorderLayout(0, 10));
        resultado.setPreferredSize(new Dimension(255, 400));
        resultado.add(resumen, BorderLayout.NORTH);
        resultado.add(desplazamiento);
        resultado.add(new JLabel("Horario de lunes a domingo"), BorderLayout.SOUTH);
        principal.add(resultado, BorderLayout.EAST);

        calcular.addActionListener(evento -> {
            LocalTime salida;
            try {
                String entrada = hora.getText().trim();
                if (!entrada.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) {
                    throw new java.time.DateTimeException("Formato de hora inválido");
                }
                salida = LocalTime.parse(entrada, FORMATO_HORA);
            } catch (java.time.DateTimeException excepcion) {
                mapa.ruta = List.of();
                mapa.repaint();
                resumen.setText("Hora inválida");
                itinerario.setText("Introduce una hora entre 00:00 y 23:59.");
                return;
            }
            Optional<Metro.Ruta> resultadoBusqueda = metro.buscar((String) origen.getSelectedItem(),
                    (String) destino.getSelectedItem(), salida);
            mapa.ruta = resultadoBusqueda.map(Metro.Ruta::estados).orElseGet(List::of);
            mapa.repaint();
            resumen.setText(resultadoBusqueda.map(r -> r.minutos() + " min · "
                    + r.transbordos() + " transbordo" + (r.transbordos() == 1 ? "" : "s"))
                    .orElse("Sin ruta en este horario"));
            itinerario.setText(resultadoBusqueda.map(Metrorrey::texto).orElse(""));
            itinerario.setCaretPosition(0);
        });
        ventana.setContentPane(principal);
        ventana.getRootPane().setDefaultButton(calcular);
        ventana.pack();
        ventana.setMinimumSize(new Dimension(950, 500));
        ventana.setLocationRelativeTo(null);
        calcular.doClick(0);
        ventana.setVisible(true);
    }

    static final class Mapa extends JPanel {
        // Centros de los iconos en la foto original (2048 × 1285), en orden de línea.
        private static final int[][][] POSICIONES = {
            {{607,398},{667,449},{726,491},{780,535},{885,602},{885,665},
             {885,729},{885,805},{885,882},{954,886},{1029,889},{1103,899},
             {1199,924},{1297,943},{1389,982},{1479,1015},{1577,1023},
             {1659,1033},{1739,1032}},
            {{1291,253},{1283,320},{1257,393},{1223,495},{1192,568},{1164,653},
             {1139,733},{1118,811},{1103,899},{1100,980},{1087,1052},
             {1113,1109},{1174,1110}},
            {{1174,1110},{1243,1075},{1266,1017},{1297,943},{1309,865},
             {1331,798},{1401,744},{1459,700},{1515,657}}
        };
        private final BufferedImage imagen;
        private List<Metro.Estado> ruta = List.of();

        Mapa(BufferedImage imagen) {
            this.imagen = imagen;
            setPreferredSize(new Dimension(940, 595));
            setBackground(new Color(0xebe6dc));
            setToolTipText("");
            getAccessibleContext().setAccessibleName("Plano de las líneas de metro");
        }

        // Usamos una escala común para conservar las proporciones de la foto.
        private double escala() {
            return Math.min(getWidth() / (double) imagen.getWidth(),
                    getHeight() / (double) imagen.getHeight());
        }

        private double margenX() {
            return (getWidth() - imagen.getWidth() * escala()) / 2;
        }

        private double margenY() {
            return (getHeight() - imagen.getHeight() * escala()) / 2;
        }

        private int[] coordenadas(Metro.Estado estado) {
            int linea = estado.linea();
            int indice = Arrays.asList(Metro.LINEAS[linea]).indexOf(estado.estacion());
            return POSICIONES[linea][indice];
        }

        @Override public String getToolTipText(java.awt.event.MouseEvent evento) {
            if (escala() == 0) return null;
            // Pasamos del píxel de la ventana a las coordenadas de la foto original.
            double x = (evento.getX() - margenX()) / escala();
            double y = (evento.getY() - margenY()) / escala();
            for (int linea = 0; linea < Metro.LINEAS.length; linea++) {
                for (int i = 0; i < Metro.LINEAS[linea].length; i++) {
                    int[] p = POSICIONES[linea][i];
                    if (Point.distance(x, y, p[0], p[1]) <= 24) return Metro.LINEAS[linea][i];
                }
            }
            return null;
        }

        private void dibujarTramo(Graphics2D g, Metro.Estado a, Metro.Estado b) {
            int[] p = coordenadas(a);
            int[] q = coordenadas(b);
            double longitud = Point.distance(p[0], p[1], q[0], q[1]);
            // Dejamos espacio en los extremos para los marcadores de estación.
            double recorte = 21 / longitud;
            Line2D tramo = new Line2D.Double(
                    p[0] + (q[0] - p[0]) * recorte, p[1] + (q[1] - p[1]) * recorte,
                    q[0] + (p[0] - q[0]) * recorte, q[1] + (p[1] - q[1]) * recorte);
            g.setStroke(new BasicStroke(30, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Color.WHITE);
            g.draw(tramo);
            g.setStroke(new BasicStroke(18, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(COLORES[a.linea()]);
            g.draw(tramo);
        }

        private void marcarEstacion(Graphics2D g, Metro.Estado estado, String etiqueta) {
            int[] centro = coordenadas(estado);
            int x = centro[0];
            int y = centro[1];
            int radio = etiqueta.isEmpty() ? 13 : 23;
            g.setColor(Color.WHITE);
            g.fillOval(x - radio - 4, y - radio - 4, 2 * radio + 8, 2 * radio + 8);
            g.setColor(new Color(0x142644));
            g.fillOval(x - radio, y - radio, 2 * radio, 2 * radio);
            if (!etiqueta.isEmpty()) {
                g.setFont(g.getFont().deriveFont(Font.BOLD, 29f));
                FontMetrics medidas = g.getFontMetrics();
                g.setColor(Color.WHITE);
                g.drawString(etiqueta, x - medidas.stringWidth(etiqueta) / 2,
                        y + (medidas.getAscent() - medidas.getDescent()) / 2);
            }
        }

        @Override protected void paintComponent(Graphics grafico) {
            super.paintComponent(grafico);
            Graphics2D g = (Graphics2D) grafico.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.translate(margenX(), margenY());
                g.scale(escala(), escala());
                g.drawImage(imagen, 0, 0, null);
                if (ruta.isEmpty()) return;

                // Atenúa el plano para que las líneas activas y sus marcadores destaquen.
                g.setColor(new Color(255, 255, 255, 158));
                g.fillRect(0, 0, imagen.getWidth(), imagen.getHeight());
                Set<String> transbordos = new HashSet<>();
                for (int i = 1; i < ruta.size(); i++) {
                    Metro.Estado a = ruta.get(i - 1);
                    Metro.Estado b = ruta.get(i);
                    if (a.linea() == b.linea()) {
                        dibujarTramo(g, a, b);
                    } else {
                        transbordos.add(a.estacion());
                    }
                }

                String origen = ruta.get(0).estacion();
                String destino = ruta.get(ruta.size() - 1).estacion();
                Set<String> marcadas = new HashSet<>();
                for (Metro.Estado estado : ruta) {
                    String nombre = estado.estacion();
                    if (!marcadas.add(nombre)) continue;
                    String etiqueta = "";
                    if (nombre.equals(origen)) {
                        etiqueta = "O";
                    } else if (nombre.equals(destino)) {
                        etiqueta = "D";
                    } else if (transbordos.contains(nombre)) {
                        etiqueta = "T";
                    }
                    marcarEstacion(g, estado, etiqueta);
                }
            } finally {
                g.dispose();
            }
        }
    }

    private static BufferedImage cargarMapa() throws IOException {
        String nombre = "plano.png";
        // En Eclipse se puede leer desde los recursos del proyecto. Desde la
        // terminal también funciona con el PNG en la carpeta de ejecución.
        InputStream recurso = Metrorrey.class.getResourceAsStream("/" + nombre);
        try (InputStream entrada = recurso != null ? recurso : Files.newInputStream(Path.of(nombre))) {
            BufferedImage imagen = ImageIO.read(entrada);
            if (imagen == null || imagen.getWidth() != 2048 || imagen.getHeight() != 1285) {
                throw new IOException("El plano debe ser la imagen original de 2048 × 1285.");
            }
            return imagen;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                new Metrorrey().mostrar(cargarMapa());
            } catch (IOException excepcion) {
                JOptionPane.showMessageDialog(null,
                        "No se pudo abrir plano.png.\n" + excepcion.getMessage(),
                        "Error al cargar el plano", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
