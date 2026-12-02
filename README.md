METRORREY · PLANIFICADOR DE RUTAS

Requisitos
JDK 17 o posterior. No requiere bibliotecas externas ni JUnit.

Archivos
Horarios.java     Horas de salida, duración entre estaciones y espera.
Metro.java        Red de estaciones, transbordos y cálculo de rutas con A*.
Metrorrey.java    Ventana Swing, plano y listado de paradas.
PruebasMetro.java Pruebas ejecutables del cálculo de rutas y horarios.
plano.png         Imagen original del mapa que utiliza la aplicación.

Eclipse
Crea un proyecto Java y copia los cuatro archivos .java y plano.png en src.
Ejecuta Metrorrey.java con Run As → Java Application.
Para comprobar el cálculo, ejecuta PruebasMetro.java de la misma forma.

Terminal
Abre la carpeta descomprimida y ejecuta:

  javac -encoding UTF-8 Horarios.java Metro.java Metrorrey.java PruebasMetro.java
  java Metrorrey

Para ejecutar las pruebas:

  java PruebasMetro

Modelo de servicio
Introduce la hora local de Monterrey en formato HH:mm. El resultado incluye
tiempo en tren, esperas y caminata. Se estiman dos minutos de caminata por
transbordo y se usa el mismo horario de terminal en ambos sentidos de L1.
