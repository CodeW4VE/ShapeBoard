# ShapeBoard

*Read this in [English](README.md).*

Scoreboards para zonas de cualquier forma. Marca una excavación o una obra con una línea de
bloques en el cielo, corre un comando, y se cuenta cada bloque que se pica o se coloca dentro de
esa forma exacta.

![Al salir de la zona el sidebar se quita, al volver a entrar vuelve, con los scores en vivo](docs/demo.gif)

Video completo con sonido: [shapeboard-demo.mp4](https://github.com/CodeW4VE/ShapeBoard/releases/download/v1.0.1/shapeboard-demo.mp4)

- Vale cualquier contorno: esquinas redondas, bultos, huecos. Lo que se pica fuera del proyecto no cuenta.
- El sidebar con la tabla solo le aparece a quien está dentro de la forma, y se va al salir.
- La tabla ordena por bloques picados, colocados o la suma. Los dos se cuentan siempre, así que
  una excavación puede pasar a obra después.
- Barras de progreso: cuánto falta en total, por capa o hasta una Y objetivo.
- Solo server-side. Los jugadores no instalan nada. No toca los teams ni sus colores.

## Instalación

1. Un server Fabric con [Fabric API](https://modrinth.com/mod/fabric-api), Minecraft 1.21 a 26.4.1.
2. Pon el jar de tu versión de Minecraft en `mods/` (ver [Qué jar](docs/reference_es.md#qué-jar)). Deja uno solo.
3. Reinicia. No hay archivo de configuración.

Minecraft 26.x pide Java 25 y, para 26.3, Fabric Loader 0.19.5 o más nuevo (0.20.1 para 26.4 y 26.4.1).

## Uso

1. Dibuja una línea cerrada de un bloque marcador (por ejemplo black concrete) a una Y por encima
   de la obra, digamos y150. Los huecos de hasta 6 bloques se puentean solos; uno más grande hace
   fallar el escaneo y te dice las coordenadas de las puntas abiertas.
2. A menos de 64 bloques de la línea, corre:

   ```
   /shapeboard create quarry minecraft:black_concrete 150
   ```

   ```
   [ShapeBoard] Shape 'quarry' created in 45 ms: 797,680 columns inside,
   outline of 4,350 blocks. Objectives: quarry_break / quarry_place.
   ```

   Para una caja, sáltate el dibujo y da dos esquinas opuestas, como en WorldEdit:
   `/shapeboard createbox canefarm 120 64 -40 151 67 -9` (x1 y1 z1 x2 y2 z2, Tab te rellena el bloque que miras y
   `~ ~ ~` es donde estás parado). Solo cuenta lo que queda entre las dos Y, ambas incluidas.
   La forma vieja, con dos esquinas y una Y techo, sigue andando y cuenta todo lo que hay debajo de esa Y:
   `/shapeboard createbox spawnzone 30640 4768 31631 6079 150`.
3. Ponle el nombre del sidebar: `/shapeboard rename quarry Big Quarry`
4. Elige por qué ordena. Por defecto es por bloques picados, así que cámbialo para una obra:

   ```
   /shapeboard metric quarry break    # picar (por defecto)
   /shapeboard metric quarry place    # construcción y decoración
   /shapeboard metric quarry both     # la suma
   ```

Desde ahí, todo lo que se pica o coloca dentro de la forma y por debajo de la Y marcadora cuenta en
los objetivos vanilla `quarry_break` y `quarry_place`. Quien entra recibe un mensaje corto encima de la hotbar (una
vez cada 15 minutos por zona) y un sidebar top 15 en vivo; si no está en el top 15, su propia línea
sale en el último hueco. `/shapeboard hide` esconde el sidebar y `/shapeboard quiet` calla los mensajes.

## Referencia

Todos los comandos, opciones y detalles están en [docs/reference_es.md](docs/reference_es.md).

## Compilar desde el código

```
./gradlew build
```

El jar cae en `build/libs/`. Java 21+, Gradle descarga todo lo demás. Eso compila para 1.21, que es la versión contra la que está escrito el código.

Para el resto de versiones de Minecraft:

```
python3 tools/multiversion.py            # todas, a build/multiversion/
python3 tools/multiversion.py 26.2       # solo una
python3 tools/multiversion.py 26.2 --errors   # solo compilar y listar todos los errores
```

Un solo código, sin una rama por versión: las diferencias entre releases de Minecraft son renombrados, y viven en una tabla de sustituciones al principio de `tools/multiversion.py`. La serie 26 además necesita otra toolchain, porque Minecraft dejó de publicarse ofuscado en 26.1 y ya no hay mappings que pedir, y ese build script se deriva de este en vez de vivir al lado. Compilar los jars de 26 en local pide un JDK 25 además del 21.

## Licencia

MIT
