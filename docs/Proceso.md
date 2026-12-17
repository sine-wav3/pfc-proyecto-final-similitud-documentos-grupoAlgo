# Informe de procesos

Proyecto final: detección de similitud entre documentos.
Fundamentos de Programación Funcional y Concurrente.

El informe de corrección argumenta que cada función calcula lo que el enunciado
pide. Este informe describe **cómo lo calcula**: qué proceso genera cada
función, cómo crece (o no) la pila de llamados, cuánto trabajo hace y, en las
versiones paralelas, cómo se reparte ese trabajo entre tareas.

## 0. Alcance, notación y supuestos

### Qué se analiza

- La versión secuencial se analiza sobre el código de `Similitud.scala`.
- Las versiones paralelas (`huellasPar`, `similitudesPar`, `fusionar`,
  `indiceInvertidoPar`, `detectarDirectoPar`, `detectarConIndicePar`) se
  analizan sobre el código transcrito en la sección 11 del informe de
  corrección y sobre las pruebas de `SimilitudParTest`. Si el archivo
  `SimilitudPar.scala` difiere de esa transcripción, la sección 5 debe
  revisarse.
- Los costos son **análisis asintótico**, no mediciones. No se hicieron
  pruebas de tiempo y por eso no aparece ningún tiempo ni aceleración medidos.

### Notación

| Símbolo | Significado |
|---|---|
| $n$ | número de documentos del corpus |
| $t$ | número de palabras de un documento |
| $k$ | tamaño del fragmento |
| $F = t - k + 1$ | fragmentos de un documento (el máximo del corpus si los largos difieren) |
| $m$ | número de parejas que se miden |
| $p$ | tope del ranking |
| $P$ | número de núcleos disponibles |

**Unidad de costo.** Una *operación sobre un fragmento* es calcular su `hash`
o compararlo con otro. Como un fragmento es un vector de $k$ palabras, cada una
cuesta $\Theta(k)$. Para no arrastrar $k$ en todas las fórmulas, el costo se da
en operaciones sobre fragmentos y se indica cuando importa el factor $k$.

### Tipos de proceso que aparecen

- **Recursivo lineal:** después del llamado recursivo queda una operación
  pendiente, así que cada llamado espera en la pila al siguiente. La pila crece
  con la entrada.
- **Iterativo (recursión de cola):** el llamado recursivo es lo último que se
  hace. No queda nada pendiente, y la pila no crece.
- **Composición de funciones de orden superior:** el código no escribe
  recursión; delega el recorrido en `map`, `filter`, `groupBy`, `flatMap`, etc.
  Son recorridos de la colección, y se describen por cuántas veces la recorren.
- **Recursivo en árbol (paralelo):** cada llamado crea dos subproblemas que
  pueden ejecutarse a la vez con `parallel`.

## 1. Resumen

| Función | Mecanismo | Proceso | Pila propia | Trabajo |
|---|---|---|---|---|
| `normalizar` | 5 operaciones de cadena y colección | sin recursión | $O(1)$ | $O(L)$, con $L$ el largo del texto |
| `fragmentos` | `aux` recursiva | **recursivo lineal** | $\Theta(F)$ | $\Theta(F)$ operaciones, $\Theta(F \cdot k)$ en total |
| `huella` | `fragmentos` y `toSet` | hereda el de `fragmentos` | $\Theta(F)$ | $\Theta(F)$ |
| `huellas` | `map` | recorrido del corpus | la de `huella` | $\Theta(n \cdot F)$ |
| `jaccard` | `intersect` y `size` | sin recursión | $O(1)$ | $\Theta(F)$ |
| `parejas` | `for` (`flatMap` y `map`) | recorrido doble | $O(1)$ | $\Theta(n^2)$ |
| `similitudes` | `map` | recorrido de las parejas | $O(1)$ | $\Theta(m \cdot F)$ |
| `indiceInvertido` | `for`, `groupBy`, `map` | recorridos en secuencia | $O(1)$ | $\Theta(n \cdot F)$ esperado |
| `parejasCandidatas` | `for`, `distinct`, `sorted` | recorridos en secuencia | $O(1)$ | $O(R \log R)$ (sección 4.6) |
| `ranking` | `aux` con `@tailrec` | **iterativo (recursión de cola)** | $O(1)$ | $O(m \cdot p)$ en el peor caso |
| `detectarDirecto` | composición | secuencial | | $\Theta(n^2 \cdot F)$ |
| `detectarConIndice` | composición | secuencial | | $\Theta(nF + R\log R + R'F + \ldots)$ (sección 6) |
| `huellasPar` | una partición, dos tareas | paralelo, **2 tareas** | | trabajo $\Theta(nF)$, sección 5.1 |
| `similitudesPar` | recursión en árbol con `corte` | paralelo en árbol | $O(\log m)$ | trabajo $\Theta(mF)$, sección 5.2 |
| `fusionar` | `foldLeft` | iterativo | $O(1)$ | $\Theta(\lvert I_2 \rvert)$ |
| `indiceInvertidoPar` | una partición, dos tareas | paralelo, **2 tareas** | | sección 5.4 |

Hay exactamente **dos procesos recursivos** en el código secuencial:
`fragmentos` (lineal) y `ranking` (de cola). Todo lo demás es composición de
funciones de la librería.

## 2. Preliminares: recursión de cola con el factorial

El factorial con acumulador es el ejemplo mínimo del proceso iterativo que
también sigue `ranking` (sección 3.2). Allí `pendientes` cumple el papel de `x`
(lo que falta por procesar) y `top` el de `acumulador` (lo que ya se resolvió).

### 2.1 Definición del algoritmo

```scala
def factorial(n: Int): BigInt = {
  @annotation.tailrec
  def loop(x: Int, acumulador: BigInt): BigInt = {
    if (x <= 1) acumulador
    else loop(x - 1, acumulador * x)
  }
  loop(n, 1)
}
```

* La función `factorial` calcula el factorial de un número `n` utilizando **recursión de cola**.
* La función interna `loop` es la que hace la recursión:

  * Recibe dos parámetros:

    * `x`: el valor actual decreciente hasta llegar a 1.
    * `acumulador`: donde se guarda el resultado parcial en cada paso.
* La anotación `@annotation.tailrec` obliga a que la función sea optimizada como recursión de cola, es decir, **no se acumulan llamados en la pila**.

### 2.2 Explicación paso a paso

#### Caso base

```scala
if (x <= 1) acumulador
```

Cuando `x` llega a `1`, la función retorna directamente el valor acumulado, evitando más llamadas.

#### Caso recursivo

```scala
loop(x - 1, acumulador * x)
```

En cada llamada:

* Se reduce el valor de `x` en 1.
* Se multiplica el acumulador por `x` y se pasa a la siguiente iteración.
* Como es recursión de cola, la llamada recursiva es la **última instrucción** en ejecutarse, lo que permite a Scala optimizar la pila.

### 2.3 Llamados de pila en recursión de cola

Ejemplo:

```scala
factorial(5)
```

| Paso | Llamado | Explicación |
|---|---|---|
| 1 | `loop(5, 1)` | llamada inicial |
| 2 | `loop(4, 5)` | acumulador = 1 * 5 |
| 3 | `loop(3, 20)` | acumulador = 5 * 4 |
| 4 | `loop(2, 60)` | acumulador = 20 * 3 |
| 5 | `loop(1, 120)` | acumulador = 60 * 2 |
| 6 | `return 120` | caso base |

### 2.4 Diferencia con recursión normal

* En **recursión normal** cada llamada queda en la pila esperando a que termine la siguiente, lo que puede causar desbordamiento si `n` es muy grande.
* En **recursión de cola**, el compilador transforma el proceso en un **bucle optimizado**, por lo que no se guarda cada llamada en la pila y el algoritmo puede ejecutarse para valores muy grandes sin problema.

### 2.5 Ejemplo de uso

```scala
val resultado = factorial(5)
println(resultado)  // 120
```

El resultado de `factorial(5)` es `120`.

### 2.6 Diagrama de llamados de pila con recursión de cola

```mermaid
sequenceDiagram
    participant Main as factorial(5)
    participant L1 as loop(5, 1)
    participant L2 as loop(4, 5)
    participant L3 as loop(3, 20)
    participant L4 as loop(2, 60)
    participant L5 as loop(1, 120)

    Main->>L1: llamada inicial
    L1->>L2: tail call con (4, 5)
    L2->>L3: tail call con (3, 20)
    L3->>L4: tail call con (2, 60)
    L4->>L5: tail call con (1, 120)
    L5-->>Main: return 120
```

## 3. Los dos procesos recursivos del código secuencial

### 3.1 `fragmentos`: proceso recursivo lineal

```scala
def aux(pos: Int): Vector[Fragmento] = {
  if (pos > ts.length - k) Vector.empty
  else ts.slice(pos, pos + k) +: aux(pos + 1)
}
```

`+:` termina en `:` y por eso es asociativo a la derecha. Scala evalúa primero
el operando izquierdo (`ts.slice(...)`) y después el derecho (`aux(pos + 1)`);
solo cuando este vuelve se hace la concatenación. Entonces cada llamado deja en
la pila su `pos` y el fragmento que ya calculó, y queda esperando el resultado
del siguiente: eso es lo que hace al proceso **recursivo lineal**.

#### Traza por sustitución

Con `ts = Vector(a, b, c, d)` y `k = 2`, donde `(a,b)` abrevia
`Vector("a","b")`. Aquí $t = 4$, $F = 3$ y el caso base se alcanza cuando
`pos > 4 - 2 = 2`.

```
fragmentos(Vector(a,b,c,d), 2)
→ aux(0)
→ (a,b) +: aux(1)
→ (a,b) +: ((b,c) +: aux(2))
→ (a,b) +: ((b,c) +: ((c,d) +: aux(3)))
→ (a,b) +: ((b,c) +: ((c,d) +: Vector()))        // 3 > 2: caso base
→ (a,b) +: ((b,c) +: Vector((c,d)))
→ (a,b) +: Vector((b,c), (c,d))
→ Vector((a,b), (b,c), (c,d))
```

La primera mitad de la traza es la **expansión**: cada línea agrega un `+:`
pendiente. La segunda es la **contracción**: al llegar al caso base, las
operaciones pendientes se resuelven de adentro hacia afuera.

#### Estado de la pila en el punto más profundo

```
aux(3)    pos = 3   devuelve Vector()          ← llamado activo
aux(2)    pos = 2   espera: (c,d) +: _
aux(1)    pos = 1   espera: (b,c) +: _
aux(0)    pos = 0   espera: (a,b) +: _
fragmentos(ts, 2)
```

#### Costos

| Medida | Valor |
|---|---|
| Llamados a `aux` | $F + 1 = t - k + 2$ (el último es el caso base) |
| Profundidad máxima de la pila | $F + 1$ marcos de `aux` |
| Tiempo | $\Theta(F)$ llamados; cada `slice` cuesta $\Theta(k)$, y `+:` sobre `Vector` es de costo constante amortizado. Total $\Theta(F \cdot k)$ |
| Espacio | $\Theta(F)$ marcos pendientes, cada uno con un fragmento de $k$ palabras |

**Consecuencia práctica.** La profundidad de la pila crece con el largo del
documento. La JVM tiene una pila de tamaño fijo y un documento lo bastante
largo puede agotarla (`StackOverflowError`); el límite depende de la
configuración de la JVM. Con los documentos de los ejemplos, que tienen
decenas de palabras, no hay riesgo. La corrección de la función no cambia.

*Variante posible.* Una versión con acumulador, `aux(pos, acc)`, sería de cola
y no crecería la pila. No se usa porque `aux` es una función interna y la
versión lineal es la que el informe de corrección demuestra por inducción
estructural.

### 3.2 `ranking`: proceso iterativo (recursión de cola)

```scala
@tailrec
def aux(pendientes: Vector[Medicion], top: Vector[Medicion]): Vector[Medicion] = {
  if (pendientes.isEmpty) top
  else {
    val m = pendientes.head
    val top2 = if (m._3 >= umbral) insertar(m, top) else top
    aux(pendientes.tail, top2)
  }
}
```

El llamado `aux(pendientes.tail, top2)` es lo último que se hace: no hay
operación pendiente después de él. Por eso el compilador lo convierte en un
ciclo con las variables `pendientes` y `top`, y la anotación `@tailrec` hace
que falle la compilación si alguien rompe esa propiedad. Es un proceso
**iterativo**: todo el estado está en los dos parámetros.

El comentario del código dice que esto podría ser un `foldLeft`. Es cierto: los
dos procesos son equivalentes. Se dejó `aux` explícita para poder mostrar el
estado en cada llamado, que es lo que hace la traza siguiente.

#### Traza

Con $\tau = 0$ y $p = 3$ sobre

```
m1 = (0,1,0.1)   m2 = (0,2,0.9)   m3 = (1,2,0.5)   m4 = (2,3,0.7)   m5 = (0,3,0.3)
```

```
aux([m1,m2,m3,m4,m5], [])
  m1: 0.1 ≥ 0   → insertar(m1, [])
aux([m2,m3,m4,m5], [(0,1,0.1)])
  m2: previos = [] (0.1 no está antes que 0.9), resto = [m1]
      → [m2, m1] → take(3)
aux([m3,m4,m5], [(0,2,0.9), (0,1,0.1)])
  m3: previos = [(0,2,0.9)], resto = [(0,1,0.1)]
      → [(0,2,0.9), (1,2,0.5), (0,1,0.1)] → take(3)
aux([m4,m5], [(0,2,0.9), (1,2,0.5), (0,1,0.1)])
  m4: previos = [(0,2,0.9)] (0.5 no está antes que 0.7)
      → [(0,2,0.9), (2,3,0.7), (1,2,0.5), (0,1,0.1)] → take(3) descarta (0,1,0.1)
aux([m5], [(0,2,0.9), (2,3,0.7), (1,2,0.5)])
  m5: previos = los tres, resto = []
      → [(0,2,0.9), (2,3,0.7), (1,2,0.5), (0,3,0.3)] → take(3) descarta m5
aux([], [(0,2,0.9), (2,3,0.7), (1,2,0.5)])
  pendientes vacío → devuelve top
```

#### Pila

```
llamado 1:  aux([m1..m5], [])
llamado 2:  aux([m2..m5], [m1])        ← reemplaza al marco anterior
   ...
llamado 6:  aux([], top)               ← un solo marco activo en todo momento
```

Hay $\lvert ss \rvert + 1$ llamados, uno por medición más el del caso base, y
**un solo marco** en la pila en todo momento. Contraste con `fragmentos`:
allí el número de marcos vivos crece con la entrada; aquí es constante.

#### Costos

| Medida | Valor |
|---|---|
| Llamados a `aux` | $m + 1$, con $m = \lvert ss \rvert$ |
| Pila | $O(1)$ |
| Tiempo por medición | $O(1)$ si no alcanza el umbral. Si lo alcanza, `insertar` hace `span`, `:+`, `++` y `take` sobre un vector de a lo sumo $p$ elementos: $O(p)$ |
| Tiempo total | $O(m \cdot p)$ en el peor caso (todas pasan el umbral); $O(m)$ si ninguna lo pasa |
| Espacio | $O(p)$ para `top` |

`pendientes.tail` y `pendientes.head` sobre un `Vector` son de costo
prácticamente constante, así que recorrer las mediciones no agrega un factor
adicional.

El desempate de `antes` (`s1 == s2` y luego `(i1, j1) < (i2, j2)`) hace que el
resultado no dependa del orden en que llegan las mediciones, y por eso la
traza anterior termina igual con cualquier permutación de `ss`.

## 4. Funciones sin recursión propia

Estas funciones no tienen un llamado a sí mismas. Su proceso es el recorrido de
las colecciones que hacen `map`, `filter`, `groupBy` y compañía. Se describe
qué se recorre y cuántas veces. La implementación interna de esos métodos es
de la librería de Scala y no forma parte de este análisis.

Estas tres funciones (`jaccard`, `parejas` y `similitudes`) no son recursivas. Se
resuelven con operaciones sobre colecciones inmutables y funciones de alto orden
(`flatMap` y `map`), así que el proceso que generan no hace crecer la pila con el
tamaño de la entrada: la altura de la pila es la misma sin importar cuántos
documentos o parejas reciba la función. Por eso, en lugar de una pila que se
apila y se desapila, lo que se muestra para cada una es la evaluación paso a paso
con el modelo de sustitución y el orden en que se hacen los llamados.

### 4.1 `normalizar`

Cinco pasos en secuencia, cada uno con una pasada sobre el texto o sobre sus
palabras:

```
"¡El Gato duerme!"
→ toLowerCase              "¡el gato duerme!"
→ replaceAll(no alfanum.)  " el gato duerme "
→ split("\\s+")            ["", "el", "gato", "duerme"]   // el vacío final lo descarta split
→ filter(_.nonEmpty)       ["el", "gato", "duerme"]
→ toVector                 Vector("el", "gato", "duerme")
```

Cinco pasadas, cada una $O(L)$ sobre el texto o sobre las palabras: $O(L)$ en
total. Sin recursión, la pila no crece.

### 4.2 `huella` y `huellas`

`huella(d, k)` es `fragmentos(...)` seguido de `toSet`. El proceso es el de
`fragmentos` (sección 3.1) más una pasada de $F$ inserciones en el conjunto,
cada una con el cálculo del `hash` de un fragmento, $\Theta(k)$:

- Tiempo: $\Theta(F \cdot k)$.
- Pila: la de `fragmentos`, $\Theta(F)$. `toSet` se ejecuta cuando `fragmentos`
  ya terminó y su pila se liberó.

`huellas(c, k)` aplica `huella` a cada documento con `map`: $n$ aplicaciones
independientes, en orden. Tiempo $\Theta(n \cdot F \cdot k)$. La pila máxima es
la de un solo documento, porque las llamadas a `huella` ocurren una tras otra.

### 4.3 `jaccard`

```scala
def jaccard(h1: Huella, h2: Huella): Double = {
  val comunes = h1.intersect(h2).size
  val union = h1.size + h2.size - comunes
  if (union == 0) 0.0 else comunes.toDouble / union
}
```

La función es una secuencia de tres pasos dentro de un bloque `{ ... }`. Los dos
primeros guardan un resultado intermedio en un `val`, y el tercero es una
expresión `if / else` cuyo valor es el resultado de la función. No hay
asignaciones que cambien ni `return`.

#### Ejemplo

Con $k = 2$, sean

```math
A = \{(a,b),\ (b,c),\ (c,d)\} \qquad B = \{(b,c),\ (c,d),\ (d,e)\}
```

La evaluación de `jaccard(A, B)` es:

| Paso | Expresión | Valor |
|---|---|---|
| 1 | `A.intersect(B)` | el conjunto con `(b,c)` y `(c,d)` |
| 2 | `comunes = A.intersect(B).size` | `2` |
| 3 | `union = A.size + B.size - comunes` | `3 + 3 - 2 = 4` |
| 4 | `union == 0` | `false` |
| 5 | `comunes.toDouble / union` | `2.0 / 4 = 0.5` |

En el paso 5 importa el `toDouble`: sin él, `2 / 4` sería una división entre
enteros y daría `0`.

Con las huellas de $d_0$ y $d_1$ del ejemplo 1 del enunciado (4 fragmentos cada
una y 2 en común) el resultado es $2 / (4 + 4 - 2) = 1/3$.

#### Orden de los llamados

```mermaid
sequenceDiagram
    participant J as jaccard(A, B)
    participant I as A.intersect(B)
    participant S as size
    J->>I: calcular la intersección
    I-->>J: conjunto de 2 fragmentos
    J->>S: tamaño de la intersección
    S-->>J: comunes = 2
    J->>S: A.size y B.size
    S-->>J: 3 y 3
    Note over J: union = 3 + 3 - 2 = 4
    Note over J: union == 0 es falso
    Note over J: 2.0 / 4 = 0.5
```

Cada llamado termina y devuelve antes de que empiece el siguiente, así que la
pila nunca tiene más de dos marcos: el de `jaccard` y el de la operación de
conjuntos que esté en curso.

#### Costo

La unión **no se construye**: se obtiene por inclusión y exclusión. Eso evita
crear un tercer conjunto. El trabajo es una intersección, que recorre una huella
y consulta cada fragmento en la otra, es decir $\Theta(F)$ consultas, cada una
de $\Theta(k)$ por el cálculo del `hash` del fragmento. Pila $O(1)$.

### 4.4 `parejas`

```scala
def parejas(n: Int): Vector[Pareja] =
  for {
    i <- (0 until n).toVector
    j <- i + 1 until n
  } yield (i, j)
```

#### En qué se traduce el `for`

La expresión `for` con `yield` no es un ciclo imperativo: es azúcar sintáctico.
El compilador traduce cada generador, menos el último, a un `flatMap`, y el
último a un `map`. Con dos generadores queda:

```scala
(0 until n).toVector.flatMap(i => (i + 1 until n).map(j => (i, j)))
```

- El `map` interno recibe un `i` fijo y construye la fila de parejas que empiezan
  en ese `i`.
- El `flatMap` externo aplica esa función a cada `i` y concatena las filas en un
  solo vector, en el orden en que se recorren.
- El `toVector` del primer generador hace que el resultado sea un `Vector`, que
  es el tipo que pide la firma.

Las dos son funciones de alto orden: reciben como argumento una función anónima
(`i => ...` y `j => (i, j)`).

#### Ejemplo: `parejas(3)`

| `i` | Rango de `j` (`i + 1 until 3`) | Fila que produce el `map` |
|---|---|---|
| 0 | 1, 2 | `(0,1)`, `(0,2)` |
| 1 | 2 | `(1,2)` |
| 2 | vacío | ninguna |

El `flatMap` concatena las tres filas y el resultado es
`Vector((0,1), (0,2), (1,2))`.

```mermaid
sequenceDiagram
    participant P as parejas(3)
    participant F as flatMap
    participant M as map interno
    P->>F: recorrer i en 0, 1, 2
    F->>M: i = 0, j en 1, 2
    M-->>F: (0,1), (0,2)
    F->>M: i = 1, j en 2
    M-->>F: (1,2)
    F->>M: i = 2, rango vacío
    M-->>F: ninguna pareja
    F-->>P: Vector((0,1), (0,2), (1,2))
```

Cada llamado al `map` interno devuelve antes de pasar al siguiente `i`. La
profundidad de la pila es siempre la misma (`parejas`, `flatMap`, la función
anónima y su `map`), sea cual sea `n`. Lo que crece con `n` es la cantidad de
veces que se repite ese ciclo de llamar y devolver, no la altura de la pila.

Cuando `n` es 0 o 1, el rango externo no tiene elementos o el único rango interno
es vacío, y el resultado es el vector vacío sin necesidad de un caso especial.

#### Costo

Genera $n(n-1)/2$ elementos: tiempo y espacio $\Theta(n^2)$. Esto no depende de
los documentos; se paga siempre en la solución directa.

### 4.5 `similitudes`

```scala
def similitudes(hs: Vector[Huella], ps: Vector[Pareja]): Vector[Medicion] =
  ps.map { case (i, j) => (i, j, jaccard(hs(i), hs(j))) }
```

`map` es la función de alto orden: recorre el vector de parejas y aplica a cada
una la función anónima que recibe. Esa función usa reconocimiento de patrones
(`case (i, j)`) para separar la pareja en sus dos posiciones, busca las dos
huellas en `hs` y arma la medición con el resultado de `jaccard`. Como `map`
devuelve un vector nuevo del mismo tamaño y en el mismo orden, hay exactamente
una medición por cada pareja recibida.

#### Ejemplo

Sean tres huellas, con $A$ y $B$ las mismas del ejemplo de `jaccard`:

```math
hs = \langle A,\ B,\ C \rangle \qquad C = \{(x,y)\} \qquad ps = \langle (0,1),\ (0,2),\ (1,2) \rangle
```

| Pareja | Llamado | Medición |
|---|---|---|
| `(0,1)` | `jaccard(A, B)` | `(0, 1, 0.5)` |
| `(0,2)` | `jaccard(A, C)` | `(0, 2, 0.0)` |
| `(1,2)` | `jaccard(B, C)` | `(1, 2, 0.0)` |

```mermaid
sequenceDiagram
    participant S as similitudes(hs, ps)
    participant M as map
    participant J as jaccard
    S->>M: recorrer ps
    M->>J: pareja (0,1): jaccard(A, B)
    J-->>M: 0.5
    M->>J: pareja (0,2): jaccard(A, C)
    J-->>M: 0.0
    M->>J: pareja (1,2): jaccard(B, C)
    J-->>M: 0.0
    M-->>S: Vector((0,1,0.5), (0,2,0.0), (1,2,0.0))
```

De nuevo la pila tiene altura constante: `similitudes`, `map`, la función
anónima y `jaccard`. Cada llamado a `jaccard` termina antes de que empiece el
de la pareja siguiente.

Esta función es la que concentra el trabajo de la solución directa: se llama a
`jaccard` una vez por pareja, y con $n$ documentos hay $n(n-1)/2$ parejas. Como
cada medición depende solo de su pareja y no de las demás, los llamados son
independientes entre sí, y eso es lo que permite repartirlos después en la
versión paralela (sección 5.2).

#### Costo

Un `map` sobre las $m$ parejas, con una llamada a `jaccard` por pareja y dos
accesos por posición a `hs` (de costo prácticamente constante en un `Vector`).
Trabajo $\Theta(m \cdot F)$, y $\Theta(n^2 \cdot F)$ cuando son todas las
parejas.

### 4.6 `indiceInvertido` y `parejasCandidatas`

Con el corpus del ejemplo 1 ($k = 3$):

```
huellas:        H0 (4 fragmentos)   H1 (4)   H2 (3)
ocurrencias:    4 + 4 + 3 = 11 parejas (fragmento, documento)
groupBy:        9 llaves distintas (11 − 2 que se repiten)
índice:         (el,gato,duerme)    → {0, 1}
                (gato,duerme,en)    → {0, 1}
                los otros 7         → un solo documento
```

El proceso tiene tres pasadas:

1. El `for` produce las $N = \sum_i \lvert H_i \rvert \leq n \cdot F$
   ocurrencias.
2. `groupBy` agrupa por fragmento: una pasada con inserciones en un mapa,
   $O(N)$ esperado.
3. `map` pasa cada grupo a un conjunto de posiciones: otra pasada de $O(N)$.

Total $\Theta(N) = O(n \cdot F)$ operaciones sobre fragmentos. Pila $O(1)$.

`parejasCandidatas` genera una pareja por cada fragmento que dos documentos
comparten. Sea

```math
R = \sum_{g} \binom{\lvert I[g] \rvert}{2} = \sum_{i<j} \lvert H_i \cap H_j \rvert \leq F \cdot \frac{n(n-1)}{2}
```

el número de parejas **antes** de quitar repetidos. En el ejemplo 1, $R = 2$
(la pareja $(0,1)$ sale de las dos entradas compartidas) y `distinct` la deja
en una. En el ejemplo 2, $R = 6 + 4 = 10$, que se reducen a $(0,1)$ y $(2,3)$.
`distinct` es una pasada con conjunto de vistos, $O(R)$ esperado, y `sorted`
cuesta $O(R' \log R')$ con $R' \leq R$ las parejas distintas. Total
$O(R \log R)$.

Este costo depende de **cuánto comparten** los documentos, no solo de $n$: si
casi no comparten, $R$ es pequeño; si comparten mucho, $R$ puede acercarse a
$F \cdot n(n-1)/2$, por encima de las $n(n-1)/2$ parejas de la solución
directa (sección 6).

## 5. Versiones paralelas

Todas usan `parallel(a, b)`, que evalúa las dos expresiones potencialmente en
paralelo y devuelve la pareja de sus valores. Este informe usa solo eso. No
supone nada sobre cómo se implementa por dentro (hilos, tareas de un pool),
y el resultado es el mismo en cualquier caso porque las funciones son puras.

### Medidas

- **Trabajo** $W$: el total de operaciones, sumando todas las tareas. Es el
  tiempo en un solo núcleo.
- **Profundidad** $S$: la longitud del camino más largo de operaciones que
  dependen una de otra. Es el tiempo con infinitos núcleos.
- Con $P$ núcleos, el tiempo está entre $\max(W/P,\ S)$ y $W/P + S$, y el
  paralelismo disponible es $W/S$.

### 5.1 `huellasPar`: una partición, dos tareas

```scala
val (izq, der) = c.splitAt(c.length / 2)
val (hi, hd) = parallel(huellas(izq, k), huellas(der, k))
hi ++ hd
```

Los dos llamados dentro de `parallel` son a `huellas`, la versión
**secuencial**, no a `huellasPar`. No hay recursión: el corpus se parte una
sola vez y se crean **dos** tareas.

Para el ejemplo 1 ($n = 3$): `splitAt(1)` da `izq = [d0]` y `der = [d1, d2]`.

```
huellasPar(c1)
├─ tarea 1: huellas([d0])         → 1 huella
└─ tarea 2: huellas([d1, d2])     → 2 huellas
hi ++ hd                          → 3 huellas, en el orden del corpus
```

| Medida | Valor |
|---|---|
| Trabajo | $\Theta(n \cdot F)$, el mismo de `huellas`, más la concatenación final |
| Profundidad | $\Theta(\tfrac{n}{2} \cdot F)$, la de la mitad más grande, más la concatenación |
| Paralelismo | a lo sumo 2: la aceleración está acotada por 2, aunque haya más núcleos |

Si el corpus tiene menos de 2 documentos no se parte y se llama a `huellas`
directamente.

### 5.2 `similitudesPar`: recursión en árbol con umbral `corte`

```scala
if (ps.length < corte || ps.length < 2) similitudes(hs, ps)
else {
  val (izq, der) = ps.splitAt(ps.length / 2)
  val (si, sd) = parallel(similitudesPar(hs, izq, corte), similitudesPar(hs, der, corte))
  si ++ sd
}
```

Esta sí es recursiva: cada llamado se parte en dos mitades que se procesan en
paralelo, hasta que el trozo es menor que `corte`, y entonces se mide
secuencialmente.

#### Traza con el ejemplo 2 ($m = 6$ parejas)

`corte = 1`: la guarda `ps.length < 2` hace que los trozos de largo 1 sean la
base.

```
similitudesPar(6 parejas)        6 ≥ 1 y 6 ≥ 2 → splitAt(3)
├─ izq (3 parejas)               splitAt(1)
│   ├─ 1 pareja:  (0,1)          base → similitudes
│   └─ 2 parejas                 splitAt(1)
│       ├─ 1 pareja: (0,2)       base
│       └─ 1 pareja: (0,3)       base
└─ der (3 parejas)               splitAt(1)
    ├─ 1 pareja:  (1,2)          base
    └─ 2 parejas                 splitAt(1)
        ├─ 1 pareja: (1,3)       base
        └─ 1 pareja: (2,3)       base
```

Seis hojas, cinco llamados a `parallel` (uno por nodo interno) y tres niveles
de partición. Las mediciones se concatenan de abajo hacia arriba con `si ++ sd`
y quedan en el orden de `parejas(4)`.

`corte = 100`: `6 < 100`, así que el primer llamado va a la base y se mide
todo con `similitudes` en una sola tarea: **cero** llamados a `parallel`. Es el
caso de la prueba con `corte` 100.

#### Costos

Sea $c_J = \Theta(F)$ el costo de medir una pareja.

| Medida | Valor |
|---|---|
| Hojas | entre $m/corte$ y $2m/corte$ (una hoja tiene menos de `corte` parejas, y su padre tenía al menos `corte`) |
| Trabajo | $\Theta(m \cdot c_J)$ más el costo de partir y concatenar en los nodos internos |
| Profundidad | $\Theta(\log(m / corte))$ niveles de partición, más $\Theta(corte \cdot c_J)$ de la hoja más grande, más las concatenaciones |
| Pila | $O(\log m)$ llamados anidados: no hay riesgo de desbordarla |

#### Efecto de `corte`

- **`corte` muy pequeño** (por ejemplo 1): hasta $m$ tareas de una sola
  pareja. Hay mucho paralelismo disponible, pero cada tarea hace poco trabajo
  ($c_J$) y el costo de crear y sincronizar tareas puede ser comparable. Con
  documentos cortos, $F$ es pequeño y el efecto es mayor.
- **`corte` muy grande** (por ejemplo 100 con $m = 6$): una sola tarea; el
  programa se comporta como el secuencial.
- **Regla práctica** (heurística, no un resultado): elegir `corte` de modo que
  haya varias veces más hojas que núcleos, es decir
  $corte \approx m / (c \cdot P)$ con $c$ entre 2 y 4, para que el reparto
  quede parejo sin crear tareas diminutas. El valor adecuado depende de la
  máquina y conviene fijarlo midiendo.

El valor de `corte` cambia cuántas tareas hay y no cambia el resultado
(informe de corrección, sección 11.2).

### 5.3 `fusionar`: proceso iterativo

```scala
i2.foldLeft(i1) { case (acc, (g, docs)) =>
  acc.updated(g, acc.getOrElse(g, Set.empty[Int]) ++ docs)
}
```

`foldLeft` recorre las entradas de `i2` una por una con un acumulador que
empieza en `i1`: es un proceso iterativo, de pila $O(1)$. Hace una actualización
del mapa por cada entrada de `i2`. Trabajo $\Theta(\lvert \text{dom}(I_2) \rvert)$
actualizaciones (cada una con el costo de unir dos conjuntos pequeños y de
calcular el `hash` del fragmento). Es **secuencial**: no hay paralelismo
dentro de esta función.

### 5.4 `indiceInvertidoPar`: una partición, dos tareas y una fusión secuencial

```scala
val mitad = hs.length / 2
val (izq, der) = hs.splitAt(mitad)
val (ii, id) = parallel(
  indiceInvertido(izq),
  indiceInvertido(der).map { case (g, docs) => g -> docs.map(_ + mitad) })
fusionar(ii, id)
```

Igual que `huellasPar`, los llamados internos son a la versión secuencial:
hay **dos** tareas y no un árbol. El proceso tiene tres fases.

Con el ejemplo 1: `mitad = 3 / 2 = 1`, `izq = [H0]`, `der = [H1, H2]`.

```
fase 1 (en paralelo)
  tarea 1: índice de [H0]                  posiciones: 0
  tarea 2: índice de [H1, H2]              posiciones: 0, 1   (relativas a der)
           y desplazamiento + mitad        posiciones: 1, 2   (las del corpus)
fase 2 (secuencial)
  fusionar(ii, id):
     (el,gato,duerme):  {0} ∪ {1} = {0, 1}
     (la,lluvia,moja):  solo en id  → {2}
```

Sin el `+ mitad`, el fragmento `(la,lluvia,moja)` de $d_2$ saldría en la
posición 1 de `der` y se asociaría al documento 1.

El `map` de desplazamiento se ejecuta **dentro de la tarea 2**, después de
construir su índice, así que alarga esa tarea.

| Fase | Quién la ejecuta | Costo |
|---|---|---|
| Índice de cada mitad | 2 tareas en paralelo | $\Theta(nF/2)$ cada una |
| Desplazamiento de la derecha | dentro de la tarea 2 | una pasada por sus entradas, hasta $\Theta(nF/2)$ |
| `fusionar` | un solo hilo | una actualización por entrada de la derecha, hasta $\Theta(nF/2)$ |

Con $T_{seq} = c_1 \cdot nF$ el costo del índice secuencial, el tiempo con dos
núcleos es aproximadamente $c_1 \cdot nF/2 + (c_3 + c_4) \cdot nF/2$, donde
$c_3$ y $c_4$ son las constantes del desplazamiento y de la fusión. La
aceleración queda acotada por

```math
\frac{2 c_1}{c_1 + c_3 + c_4} < 2
```

y puede ser cercana a 1 si el desplazamiento y la fusión cuestan lo mismo que
construir el índice. Esto no se puede decidir sin medir. Lo que sí se puede
afirmar del diseño es que **no pasa de 2** y que la fusión final es una parte
secuencial que no se reparte.

### 5.5 `detectarDirectoPar` y `detectarConIndicePar`

Son las secuenciales con tres funciones cambiadas por su versión paralela. Cada
etapa se ejecuta una tras otra; solo dentro de algunas hay paralelismo:

| Etapa | `detectarDirectoPar` | `detectarConIndicePar` |
|---|---|---|
| Huellas | `huellasPar`: 2 tareas | `huellasPar`: 2 tareas |
| Índice | — | `indiceInvertidoPar`: 2 tareas y fusión secuencial |
| Parejas | `parejas`: **secuencial**, $\Theta(n^2)$ | `parejasCandidatas`: **secuencial**, $O(R \log R)$ |
| Mediciones | `similitudesPar`: **árbol**, el paralelismo principal | `similitudesPar`: **árbol** |
| Ranking | `ranking`: **secuencial**, hasta $O(m \cdot p)$ | `ranking`: **secuencial**, hasta $O(m \cdot p)$ |

#### Límite por la parte secuencial

Si una fracción $s$ del trabajo es secuencial, la aceleración con $P$ núcleos
no supera

```math
\frac{1}{s + (1 - s)/P} \leq \frac{1}{s}
```

(ley de Amdahl). La única etapa con paralelismo que crece con la entrada es
`similitudesPar`. Las demás o están acotadas por 2 (`huellasPar`,
`indiceInvertidoPar`) o son secuenciales.

- En `detectarDirectoPar`, el trabajo dominante es $\Theta(n^2 \cdot F)$ en
  `similitudesPar`, frente a $\Theta(n^2)$ de `parejas`: la parte secuencial de
  las parejas es una fracción de orden $1/F$.
- El `ranking` es la parte secuencial a vigilar. En el peor caso
  (muchas mediciones superan el umbral) cuesta $O(m \cdot p)$, comparable al
  trabajo de las mediciones si $p$ es del orden de $F$. Con un umbral alto
  descarta casi todo y cuesta $O(m)$.
- En `detectarConIndicePar` se suman la fusión de `indiceInvertidoPar` y
  `parejasCandidatas`, ambas secuenciales.

## 6. Comparación entre la solución directa y la del índice

Mismo corpus, mismas huellas; lo que cambia es **cuántas parejas se miden**.
Para el ejemplo 2 ($n = 4$, $k = 3$, $\tau = 0.3$, $p = 5$):

| | `detectarDirecto` | `detectarConIndice` |
|---|---|---|
| Parejas generadas | 6 (`parejas(4)`) | 10 antes de `distinct` ($R = 6 + 4$), 2 después |
| Mediciones con `jaccard` | 6 | 2 |
| Ranking resultante | $(0,1,0.75)$ y $(2,3,0.5)$ | el mismo |

De las 6 mediciones de la directa, 4 dan $0$ (las parejas entre un documento
sobre funciones recursivas y uno sobre paralelismo), y son las que el índice
se ahorra. La propiedad 2 del informe de corrección garantiza que no se pierde
ninguna pareja con similitud positiva.

Comparación general:

| | Directa | Con índice |
|---|---|---|
| Parejas | $n(n-1)/2$ siempre | solo las que comparten algún fragmento |
| Mediciones | $\Theta(n^2 \cdot F)$ | $\Theta(R' \cdot F)$, con $R'$ las parejas distintas con fragmento común |
| Trabajo extra | — | índice $\Theta(nF)$ y generación de candidatas $O(R \log R)$ |

El índice conviene cuando los documentos comparten poco: entonces $R' \ll n^2$
y se ahorran casi todas las mediciones. Si comparten mucho, $R$ puede llegar a
$F \cdot n(n-1)/2$, mayor que la cantidad de parejas de la directa, y el trabajo
extra de armar y deduplicar las candidatas puede anular el ahorro. Es un
resultado asintótico: qué solución es más rápida en la práctica depende de los
datos y habría que medirlo.

## 7. Observaciones

1. **Dos procesos recursivos.** `fragmentos` es recursivo lineal y su pila
   crece con el largo del documento; `ranking` es de cola y usa pila constante.
   Es la diferencia que ilustran las trazas de la sección 3.
2. **Pila de `fragmentos`.** Para documentos muy largos puede desbordar la
   pila de la JVM. No ocurre con los tamaños de los ejemplos.
3. **`huellasPar` e `indiceInvertidoPar` solo usan 2 tareas.** Su aceleración
   está acotada por 2 sin importar cuántos núcleos haya. El paralelismo que
   crece con la entrada está en `similitudesPar`.
4. **`indiceInvertidoPar` tiene una parte secuencial** (el desplazamiento y la
   fusión) que puede dejar la aceleración cerca de 1.
5. **`corte` controla el reparto de `similitudesPar`.** Demasiado pequeño crea
   tareas diminutas; demasiado grande deja núcleos sin trabajo. Su valor no
   afecta el resultado.
6. **`ranking` es el cuello de botella secuencial** cuando el umbral es bajo y
   $p$ es grande.
7. **`parejasCandidatas` puede generar más parejas que `parejas`** antes de
   quitar repetidos, si los documentos comparten muchos fragmentos.
8. **Todo el análisis es asintótico.** No se tomaron tiempos. Para sostener
   afirmaciones de aceleración haría falta medir las cuatro versiones sobre
   corpus de tamaños crecientes (por ejemplo con `corpusAlAzar` y
   `corpusConCopias`, que ya están en el proyecto), con el mismo `k`, `umbral`
   y `p`, y varios valores de `corte`.