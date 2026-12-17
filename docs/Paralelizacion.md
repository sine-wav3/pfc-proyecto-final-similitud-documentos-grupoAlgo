# Informe de paralelización

## Resumen

- La paralelización de la solución directa rinde mucho: a $n = 400$ pasa de 3875.0 ms a 360.5 ms (10.75×, 90.7 %).
- El índice invertido reduce las comparaciones unas 11 veces (de 79800 a 7274 parejas) y acelera la solución secuencial 3.58×.
- Las dos ganancias **no se acumulan**. La solución con índice paralela solo es 1.73× más rápida que la secuencial con índice, y `detectarDirectoPar` (360.5 ms) le gana a `detectarConIndicePar` (640.1 ms).
- La causa es que, una vez que el índice descarta la mayoría de las parejas, lo que domina el tiempo es construir el índice (53 % del tiempo secuencial), y esa etapa casi no se reparte porque la fusión de mapas es secuencial. Con la ley de Amdahl el techo corregido de esa solución es de unas 2×.

## Qué se paralelizó

Todas las versiones paralelas usan el paquete `common` (`parallel` y `task`) y estructuras inmutables. Las tareas no comparten estado, así que no hace falta sincronización.

- **`huellasPar` (paralelismo de datos).** Cada documento se resume sin mirar a los demás. El corpus se divide en dos mitades, cada una se resume en una tarea y los resultados se concatenan. Como hay solo dos tareas, esta etapa no puede pasar de 2×.
- **`similitudesPar` (paralelismo de tareas, divide y vencerás).** Si quedan menos de `corte` parejas se resuelven de forma secuencial. Si no, el vector de parejas se parte en dos mitades que se calculan en paralelo y se concatenan. Es la etapa que más trabajo reparte, porque crece con $n^2$.
- **`indiceInvertidoPar` y `fusionar` (paralelismo de tareas).** El índice de cada mitad del corpus se construye en paralelo. Luego `fusionar` combina los dos mapas: si un fragmento está en ambos, el resultado es la unión de sus conjuntos. A la mitad derecha se le corrige el desplazamiento de posiciones. La construcción de cada mitad corre en paralelo, pero la fusión corre en un solo hilo.
- **`detectarDirectoPar`.** Encadena `huellasPar`, `parejas`, `similitudesPar` sobre todas las parejas y `ranking`.
- **`detectarConIndicePar`.** Encadena `huellasPar`, `indiceInvertidoPar`, `parejasCandidatas`, `similitudesPar` sobre las candidatas y `ranking`.

### Qué no se paralelizó y por qué

| Función | Tiempo secuencial a $n = 400$ | Motivo |
|---|---|---|
| `parejas` | 1.1 ms | Es demasiado barata: repartirla costaría más de lo que ahorra. |
| `parejasCandidatas` | 20.8 ms | Hace una sola pasada sobre el índice y pesa el 2 % de la solución con índice. |
| `ranking` | 0.3 ms (candidatas) / 4.1 ms (todas) | Es un filtro y un ordenamiento global sobre un vector pequeño. |
| `fusionar` | incluida en `indiceInvertidoPar` | Une dos mapas y exige un hilo. Resultó ser el cuello de botella (ver análisis, punto 5). |

Estas funciones, junto con la fusión, forman la parte secuencial de la ley de Amdahl.

## Condiciones de la medición

| Parámetro | Valor |
|---|---|
| Palabras por documento, `t` | 500 |
| Vocabulario, `v` | 40 |
| Tamaño de fragmento, `k` | 4 |
| Corte | 128 |
| Núcleos de la máquina | 10 |
| $P$ usado en la ley de Amdahl | 16 |
| Versión de la JVM | 17.0.2.1 |
| Repeticiones por punto y estadístico reportado | _(completar: número de repeticiones, calentamiento y si es mediana o promedio)_ |

Cada tabla se midió en una corrida distinta, así que el mismo punto varía entre tablas. Por ejemplo, la solución directa secuencial con $n = 50$ da 82.1 ms en la Tabla 1 y 68.5 ms en la Tabla 2, y con $n = 200$ da 1169.6 ms y 1066.8 ms. La variación entre tablas va del 4 % al 17 %, mayor en los tamaños pequeños. Por eso no se interpretan diferencias menores a ese orden.

La columna «Aceleración (%)» es la reducción de tiempo, $100\,(1 - T_{par}/T_{sec})$. El factor de aceleración es $S = T_{sec}/T_{par}$. Por ejemplo, 90.7 % equivale a $S = 10.75$.

## Resultados

### Tabla 1: la solución directa contra su versión paralela

| Docs `n` | Secuencial (ms) | Paralela (ms) | Aceleración (%) |
|---|---|---|---|
| 50 | 82.1 | 21.0 | 74.4 |
| 100 | 261.4 | 34.6 | 86.8 |
| 200 | 1169.6 | 115.9 | 90.1 |
| 400 | 3875.0 | 360.5 | 90.7 |

### Tabla 2: los dos algoritmos secuenciales, y cuántas parejas sobreviven

| Docs `n` | Parejas totales | Candidatas | Directo (ms) | Con índice (ms) |
|---|---|---|---|---|
| 50 | 1225 | 120 | 68.5 | 85.6 |
| 100 | 4950 | 442 | 251.6 | 188.8 |
| 200 | 19900 | 1835 | 1066.8 | 433.7 |
| 400 | 79800 | 7274 | 4034.2 | 1127.8 |

### Tabla 3: la solución con índice, secuencial contra paralela

| Docs `n` | Con índice (ms) | Con índice paralela (ms) | Aceleración (%) |
|---|---|---|---|
| 50 | 72.2 | 68.4 | 5.3 |
| 100 | 170.9 | 144.2 | 15.6 |
| 200 | 406.7 | 273.5 | 32.8 |
| 400 | 1104.4 | 640.1 | 42.0 |

### Supervivencia al índice ($n = 100$, $t = 500$)

| `v` | `k` | Parejas totales | Candidatas | Sobreviven (%) |
|---|---|---|---|---|
| 20 | 3 | 4950 | 4950 | 100.0 |
| 40 | 3 | 4950 | 4839 | 97.8 |
| 40 | 4 | 4950 | 420 | 8.5 |
| 40 | 5 | 4950 | 8 | 0.2 |
| 100 | 3 | 4950 | 1094 | 22.1 |
| 100 | 4 | 4950 | 11 | 0.2 |
| 400 | 4 | 4950 | 0 | 0.0 |

### Barrido del corte ($n = 400$)

| Corte | Directo par. (ms) | Con índice par. (ms) |
|---|---|---|
| 8 | 361.9 | 625.9 |
| 32 | 359.2 | 622.7 |
| 128 | 360.0 | 619.4 |
| 512 | 369.2 | 617.3 |
| 2048 | 391.9 | 654.4 |
| 8192 | 379.5 | 923.2 |
| 32768 | 1106.4 | 922.3 |

### Desglose por etapas ($n = 400$, corte = 128)

| Etapa | Secuencial (ms) | Paralela (ms) | Se reparte |
|---|---|---|---|
| huellas | 75.2 | 40.1 | sí |
| indiceInvertido | 526.1 | 465.6 | sí (la fusión no) |
| parejasCandidatas | 20.8 | - | no |
| parejas (directa) | 1.1 | - | no |
| similitudes sobre candidatas | 374.3 | 38.4 | sí |
| similitudes sobre todas | 3675.5 | 315.3 | sí |
| ranking sobre candidatas | 0.3 | - | no |
| ranking sobre todas | 4.1 | - | no |

### Ley de Amdahl ($P = 16$)

| Solución | Total secuencial (ms) | Parte secuencial (ms) | Fracción `s` | Techo con $P = 16$ | Techo con $P \to \infty$ |
|---|---|---|---|---|---|
| directa | 3755.9 | 5.2 | 0.001 | 15.7 | 726.0 |
| con índice | 996.7 | 21.1 | 0.021 | 12.1 | 47.2 |

## Análisis

### 1. Dónde gana el paralelismo y dónde pesa la sobrecarga

**Solución directa.** Gana en todos los tamaños medidos:

| $n$ | Aceleración | Eficiencia con $P = 16$ |
|---|---|---|
| 50 | 3.9× | 24 % |
| 100 | 7.6× | 47 % |
| 200 | 10.1× | 63 % |
| 400 | 10.8× | 67 % |

La ganancia crece con $n$ y se aplana entre 200 y 400. El trabajo que se reparte son las $n(n-1)/2$ comparaciones, que pesan el 98 % del tiempo a $n = 400$ y crecen como $n^2$. Lo que no se reparte, o se reparte en poco, crece solo como $n$. Con $n = 50$ hay apenas 82 ms de trabajo. Las 1225 parejas se parten en unas 16 tareas de unas 77 parejas, a unos 46 µs por pareja, es decir, unos 3.5 ms de trabajo por tarea. En ese tamaño pesan los costos fijos (arranque del grupo de hilos, `huellasPar` con solo dos tareas). Aun así ahorra 61 ms, y en el rango medido no hay ningún tamaño donde la directa paralela pierda contra la secuencial.

**Solución con índice.** Con $n = 50$ la ganancia es de 5.3 % (1.06×): no se gana ni se pierde. Hay 120 candidatas y el corte es 128, así que `similitudesPar` ni siquiera crea tareas y las comparaciones (unos 6 ms) corren en un solo hilo. Lo único repartido es `huellasPar` y las dos mitades del índice. Desde $n = 100$ la paralela gana (1.19×, 1.49× y 1.73× para $n$ = 100, 200 y 400), pero muy por debajo de la directa (ver punto 5).

**Efecto de `t`.** Todas las mediciones se hicieron con $t = 500$ y solo se varió $n$, así que el efecto de $t$ no está medido. Como cada huella tiene $t - k + 1$ fragmentos y calcular el índice de Jaccard cuesta una intersección proporcional a ese tamaño, el costo por pareja crece con $t$. Es razonable esperar que un $t$ mayor reparta más trabajo por tarea y favorezca al paralelismo, y que un $t$ menor haga lo contrario, pero esto es un argumento y no una medición.

### 2. Valor de corte

Con las 79800 parejas de la directa y las 7274 candidatas del índice, el número aproximado de tareas hoja para cada corte (suponiendo que cada paso parte el vector por la mitad y se resuelve en secuencial cuando quedan menos de `corte` parejas) es:

| Corte | Tareas, directa | Tareas, con índice |
|---|---|---|
| 8 | 16384 | 1024 |
| 32 | 4096 | 256 |
| 128 | 1024 | 64 |
| 512 | 256 | 16 |
| 2048 | 64 | 4 |
| 8192 | 16 | 1 (secuencial) |
| 32768 | 4 | 1 (secuencial) |

La curva tiene tres zonas:

- **Meseta entre 8 y 512.** La directa se queda entre 359.2 y 369.2 ms (diferencia del 2.8 %) y la solución con índice entre 617.3 y 625.9 ms (1.4 %). Esas diferencias están dentro del ruido entre corridas descrito antes. Comparar una pareja cuesta unos 46 µs, y con corte 8 cada tarea trabaja unas cinco parejas (unos 0.2 ms), de modo que crear 16384 tareas no se nota. En el rango medido no se llegó al punto donde la sobrecarga de crear tareas empieza a pesar.
- **Corte grande: pocas tareas.** Con 2048 la directa sube a 391.9 ms (+9 %), y con 32768 queda en 4 tareas y pasa a 1106.4 ms (3 veces más lenta). En la solución con índice, desde 8192 las 7274 candidatas ya no se parten, y el tiempo salta a unos 923 ms. Eso coincide con la suma de las etapas con las comparaciones en secuencial (40.1 + 465.6 + 20.8 + 374.3 + 0.3 ≈ 901 ms).
- **Sensibilidad.** La solución con índice reacciona menos al corte porque su etapa dominante, el índice, no depende de él.

**Valor elegido: 128.** Está en el centro de la meseta, a 0.2 % del mejor valor de la directa (32: 359.2 ms) y a 0.3 % del mejor de la solución con índice (512: 617.3 ms). Con 1024 y 64 tareas hay muchas más tareas que hilos (el planificador puede balancear la carga) y cada tarea sigue siendo lo bastante grande para amortizar su creación. Un valor en el centro de la meseta también tolera mejor un cambio de máquina que uno en el borde.

### 3. Efecto de `v` y `k` sobre las parejas candidatas

Si dos documentos de $t$ palabras se escriben con un vocabulario de $v$ palabras al azar, la cantidad esperada de coincidencias de fragmentos entre ellos es

$$\lambda = \frac{(t-k+1)^2}{v^k},$$

porque hay $(t-k+1)^2$ posibles pares de posiciones y cada par coincide con probabilidad $v^{-k}$. La probabilidad de que la pareja sea candidata se aproxima por $1 - e^{-\lambda}$. Con $t = 500$ el modelo y la medición son:

| `v` | `k` | $\lambda$ | Predicho (%) | Medido (%) |
|---|---|---|---|---|
| 20 | 3 | 31.0 | 100.0 | 100.0 |
| 40 | 3 | 3.88 | 97.9 | 97.8 |
| 40 | 4 | 0.0965 | 9.2 | 8.5 |
| 40 | 5 | 0.0024 | 0.24 | 0.2 |
| 100 | 3 | 0.248 | 22.0 | 22.1 |
| 100 | 4 | 0.0025 | 0.25 | 0.2 |
| 400 | 4 | $9.6\times 10^{-6}$ | 0.001 | 0.0 |

El modelo concuerda con las mediciones. Cada unidad más de $k$ divide $\lambda$ por $v$, y subir $v$ de 40 a 100 con $k = 4$ lo divide por $2.5^4 \approx 39$ (de 8.5 % a 0.2 %). El efecto sobre el índice es el siguiente:

- Con $v = 20$ y $k = 3$ sobreviven todas las parejas, el índice no descarta nada y solo agrega el costo de construirlo.
- Con $v = 400$ y $k = 4$ no sobrevive ninguna, y entonces no queda nada que comparar.
- Solo dos combinaciones caen en el régimen útil (entre 5 % y 80 %): $v = 40, k = 4$ (8.5 %) y $v = 100, k = 3$ (22.1 %).

Por eso los experimentos se hicieron con $v = 40$ y $k = 4$. Como esa fracción no depende de $n$, se mantuvo estable entre 8.9 % y 9.8 % en la Tabla 2 (120/1225, 442/4950, 1835/19900 y 7274/79800).

### 4. Cuál de los dos cambios rinde más

| Cambio, $n = 400$ | Antes (ms) | Después (ms) | Aceleración |
|---|---|---|---|
| Paralelismo sobre la directa (Tabla 1) | 3875.0 | 360.5 | 10.75× |
| Índice sobre la directa secuencial (Tabla 2) | 4034.2 | 1127.8 | 3.58× |
| Paralelismo sobre el índice (Tabla 3) | 1104.4 | 640.1 | 1.73× |
| Ambos sobre la directa secuencial (Tablas 1 y 3) | 3875.0 | 640.1 | 6.05× |

En esta máquina y con este régimen rinde más el paralelismo. Además, el mejor tiempo absoluto lo da `detectarDirectoPar` (360.5 ms), por delante de `detectarConIndicePar` (640.1 ms).

El índice reduce las comparaciones unas 11 veces de forma estable (10.2×, 11.2×, 10.8× y 11.0× para $n$ = 50, 100, 200 y 400), pero tiene un costo fijo. Su ganancia crece con $n$: a $n = 50$ es más lento que la directa (85.6 ms contra 68.5 ms, 0.8×), y luego pasa a 1.33×, 2.46× y 3.58×. Construir el índice cuesta tiempo proporcional a $n \cdot t$, mientras que las comparaciones crecen con $n^2$. Con $n = 400$, construir el índice (526.1 ms secuencial, 465.6 ms paralelo) cuesta más que toda la `detectarDirectoPar` (360.5 ms). Con esta implementación, la solución con índice no le gana a la directa paralela a $n = 400$ aunque casi ninguna pareja sobreviviera.

### 5. ¿Se acumulan las dos ganancias?

No. Si las ganancias se multiplicaran se esperaría algo cercano a $3.58 \times 10.75 \approx 38\times$ sobre la directa secuencial. Lo medido es 6.05× (3875.0 / 640.1), o 6.30× contra 4034.2 ms. Aplicar el paralelismo sobre el índice da solo 1.73× (42.0 % de reducción), mientras que sobre la directa daba 10.75×.

Para explicar a dónde se fue el trabajo, el desglose a $n = 400$ es:

| Etapa | Secuencial (ms) | % del total | Paralela (ms) | Aceleración |
|---|---|---|---|---|
| huellas | 75.2 | 7.5 | 40.1 | 1.88× |
| indiceInvertido | 526.1 | 52.8 | 465.6 | 1.13× |
| parejasCandidatas | 20.8 | 2.1 | 20.8 | 1× |
| similitudes (candidatas) | 374.3 | 37.6 | 38.4 | 9.75× |
| ranking | 0.3 | 0.03 | 0.3 | 1× |
| **Total** | **996.7** | 100 | **565.2** | **1.76×** |

- **El índice se llevó el trabajo que sí se repartía.** En la directa, las comparaciones eran el 98 % del tiempo (3675.5 de 3755.9 ms) y se repartían con eficiencia (11.66×). El índice las redujo a 374.3 ms, que siguen repartiéndose bien (9.75×), pero ya solo son el 38 % de la solución. El tiempo restante se va a la construcción del índice (53 %), que sigue prácticamente igual de lenta en paralelo (526.1 → 465.6 ms).
- **Por qué esa etapa no se reparte.** `fusionar` corre en un solo hilo, y cada fusión recorre y reinserta las entradas de uno de los dos mapas. En el nivel superior del árbol de tareas, la fusión une dos mapas de casi 100 000 entradas cada uno. Si el índice se partió una sola vez, cada mitad tardaría unos 263 ms en paralelo y los 203 ms que faltan hasta 465.6 serían la fusión y otros costos. Esta cuenta es una estimación y no una medición. También es plausible que haya presión sobre el recolector de basura, porque se crean muchos conjuntos pequeños, pero eso no se midió.
- **Quién domina ahora.** En la solución con índice paralela, la construcción del índice pesa el 82 % del tiempo (465.6 de 565.2 ms). Las comparaciones, que eran el cuello de botella antes de aplicar el índice, quedaron en el 7 % (38.4 ms).

El resultado es que el índice quita justamente la parte de la solución que mejor se paralelizaba, y lo que queda es la parte que no se reparte.

La suma de las etapas paralelas (565.2 ms) da 10 % menos que lo medido directamente (640.1 ms). Esa diferencia son costos entre etapas (reparto de tareas, memoria) que el desglose no recoge.

### 6. Techo de la ley de Amdahl

La ley dice que, si una fracción $s$ del tiempo secuencial no se puede repartir, la aceleración con $P$ procesadores cumple

$$S(P) \le \frac{1}{s + \dfrac{1-s}{P}}, \qquad S(\infty) \le \frac{1}{s}.$$

**De dónde sale `s`.** Se obtiene del desglose por etapas, a partir de la corrida secuencial. La parte secuencial es la suma de los tiempos de las etapas que el código no reparte, y $s$ es ese tiempo sobre el total:

- Solución directa: `parejas` (1.1 ms) más `ranking` (4.1 ms) dan 5.2 ms sobre 3755.9 ms, es decir, $s \approx 0.0014$ (la tabla lo muestra redondeado como 0.001).
- Solución con índice: `parejasCandidatas` (20.8 ms) más `ranking` (0.3 ms) dan 21.1 ms sobre 996.7 ms, es decir, $s = 0.021$.

**Solución directa.** El techo con $P = 16$ es 15.7× y lo medido es 10.75×, el 68 % del techo. La brecha de unos 121 ms (360.5 ms medidos contra unos 240 ms ideales) viene de dos etapas. `huellasPar` usa solo dos tareas: 40.1 ms contra 4.7 ms si el reparto fuera ideal (unos 35 ms de diferencia). La comparación de parejas obtiene 11.66× en lugar de 16× (315.3 ms contra 229.7 ms, unos 86 ms de diferencia). La ley de Amdahl, con una fracción secuencial tan pequeña, se cumple y el techo teórico no se alcanza por la eficiencia imperfecta de las etapas repartidas.

**Solución con índice: el techo de la tabla no sirve.** El techo de 12.1× (47.2× con $P \to \infty$) supone que toda la construcción del índice se reparte, y la medición lo contradice: se obtuvo 1.73× (1.76× con la suma de etapas). El error está en la hipótesis de $s$: en la tabla se contó `indiceInvertido` entera como repartible, cuando su fusión es secuencial y casi no hay aceleración en la etapa (1.13×).

Para obtener una cota honesta, se cuenta toda la etapa del índice paralelo (465.6 ms) como secuencial. Es una cota superior de $s$, porque esa etapa sí repartió un poco de trabajo:

$$s = \frac{465.6 + 20.8 + 0.3}{996.7} = 0.488.$$

| | $s$ | Techo con $P = 16$ | Techo con $P \to \infty$ | Medido |
|---|---|---|---|---|
| con índice (tabla original) | 0.021 | 12.1× | 47.2× | 1.73× |
| con índice (fusión secuencial) | 0.488 | 1.92× | 2.05× | 1.73× (1.76× por etapas) |

Con el $s$ corregido el techo de la implementación es de unas 2× y lo medido es el 84 %–92 % de él (1.73× y 1.76× sobre 1.92×). La diferencia restante es la eficiencia imperfecta de las etapas repartidas, como en la directa. Para pasar de 2× habría que reducir la fracción secuencial, en particular `fusionar`. Una idea que queda sin probar es repartir los fragmentos por hash entre las tareas, de modo que cada tarea construya un trozo con claves disjuntas y la fusión quede en unir mapas sin tocar los conjuntos.

**Conclusión.** En esta implementación y régimen ($t = 500$, $v = 40$, $k = 4$, $n$ hasta 400), la ley de Amdahl se cumple en las dos soluciones. El techo de la directa es 15.7× (medido 10.75×) y el de la solución con índice es de unas 2× (medido 1.73×). Aplicar el índice mejora el algoritmo, pero baja el techo de aceleración que se puede obtener con paralelismo.