# Informe de paralelización

Reemplace el contenido de este archivo por el informe de su equipo. La forma de
las tablas y las preguntas que hay que responder son las del enunciado.

## Qué se paralelizó

Explique, función por función, qué se reparte y cómo. Diga dónde hay
paralelismo de datos, donde cada documento se resume por separado, y dónde hay
paralelismo de tareas, donde se parte en dos el trabajo y se vuelve a partir
hasta el corte.

Diga también qué decidió no paralelizar y por qué.

## Condiciones de la medición

| Parámetro | Valor |
|---|---|
| Palabras por documento, `t` |500 |
| Vocabulario, `v` |40 |
| Tamaño de fragmento, `k` |4 |
| Corte |128 |
| Núcleos de la máquina |10 |
| Versión de la JVM | 17.0.2.1 |

Diga cuántas veces midió cada punto y si reporta la mediana o el promedio. Una
sola corrida no sirve: la primera paga la compilación de la JVM.

## Tabla 1: la solución directa contra su versión paralela

| Docs `n` | Secuencial (ms) | Paralela (ms) | Aceleración (%) |
|---|---|---|---|
| 50 |82.1 |21.0 |74.4 |
| 100 |261.4 |34.6 |86.8 |
| 200 |1169.6 |115.9 |90.1 |
| 400 |3875.0 |360.5 |90.7 |

## Tabla 2: los dos algoritmos secuenciales, y cuántas parejas sobreviven

| Docs `n` | Parejas totales | Candidatas | Directo (ms) | Con índice (ms) |
|---|---|---|---|---|
| 50 |1225 |120 |68.5 |85.6 |
| 100 |4950 |442 |251.6 |188.8 |
| 200 |19900 |1835 |1066.8 |433.7 |
| 400 |79800 |7274 |4034.2 |1127.8 |

## Tabla 3: la solución con índice, secuencial contra paralela

Esta es la que falta en el enunciado y la que suele dar la sorpresa. Mídala.

| Docs `n` | Con índice (ms) | Con índice paralela (ms) | Aceleración (%) |
|---|---|---|---|
| 50 |72.2 |68.4 |5.3 |
| 100 |170.9 |144.2 |15.6 |
| 200 |406.7 |273.5 |32.8 |
| 400 |1104.4 |640.1 |4.0 |

## Análisis

Responda cada punto con los números de sus tablas a la vista:

1. En qué tamaños de `(n, t)` el paralelismo gana, y en qué tamaños la
   sobrecarga de crear tareas pesa más que el trabajo repartido.
2. Qué valor de corte funciona mejor en su máquina, y por qué ese.
3. Qué efecto tienen el vocabulario `v` y el tamaño de fragmento `k` sobre el
   número de parejas candidatas, con la fracción de supervivencia medida.
4. Cuál de los dos cambios rinde más, el índice invertido o el paralelismo.
5. Si las dos ganancias se acumulan. Aplique el índice y el paralelismo a la vez
   y compare contra aplicar solo el índice. Si la aceleración que traía el
   paralelismo se desvanece, explique a dónde se fue el trabajo: qué parte del
   cálculo domina el tiempo cuando el índice ya descartó la mayoría de las
   parejas, y por qué esa parte no se está repartiendo.
6. Cuál es el techo de aceleración de su implementación según la ley de Amdahl,
   y cómo se compara con lo que midió.

La fracción secuencial que entra en la ley de Amdahl no se supone: se mide.
Diga de dónde sacó la suya.

## Supervivencia al Ýndice (n = 100, t = 500)

| `v` | `k` | Parejas totales | Candidatas | Sobreviven (%) |
|---|---|---|---|---|
| 20 | 3 | 4950 | 4950 | 100.0 |
| 40 | 3 | 4950 | 4839 | 97.8 |
| 40 | 4 | 4950 | 420 | 8.5 |
| 40 | 5 | 4950 | 8 | 0.2 |
| 100 | 3 | 4950 | 1094 | 22.1 |
| 100 | 4 | 4950 | 11 | 0.2 |
| 400 | 4 | 4950 | 0 | 0.0 |

## Barrido del corte (n = 400)

| Corte | Directo par. (ms) | Con Ýndice par. (ms) |
|---|---|---|
| 8 | 361.9 | 625.9 |
| 32 | 359.2 | 622.7 |
| 128 | 360.0 | 619.4 |
| 512 | 369.2 | 617.3 |
| 2048 | 391.9 | 654.4 |
| 8192 | 379.5 | 923.2 |
| 32768 | 1106.4 | 922.3 |

## Desglose por etapas (n = 400, corte = 128)

| Etapa | Secuencial (ms) | Paralela (ms) | Se reparte |
|---|---|---|---|
| huellas | 75.2 | 40.1 | sÝ |
| indiceInvertido | 526.1 | 465.6 | sÝ (la fusi¾n no) |
| parejasCandidatas | 20.8 | - | no |
| parejas (directa) | 1.1 | - | no |
| similitudes sobre candidatas | 374.3 | 38.4 | sÝ |
| similitudes sobre todas | 3675.5 | 315.3 | sÝ |
| ranking sobre candidatas | 0.3 | - | no |
| ranking sobre todas | 4.1 | - | no |

## Ley de Amdahl (16 n·cleos)

| Soluci¾n | Total secuencial (ms) | Parte secuencial (ms) | Fracci¾n `s` | Techo con P n·cleos | Techo con P?? |
|---|---|---|---|---|---|
| directa | 3755.9 | 5.2 | 0.001 | 15.7 | 726.0 |
| con Ýndice | 996.7 | 21.1 | 0.021 | 12.1 | 47.2 |