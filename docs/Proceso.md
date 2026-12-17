# Informe de procesos

El código tiene tres funciones recursivas: `aux` de `fragmentos` y `aux` de `ranking` (versión secuencial), y `similitudesPar` (versión paralela). La primera genera un proceso recursivo de pila, la segunda uno iterativo (de cola) y la tercera un proceso recursivo en árbol, que es el que produce el paralelismo.

---

## 1. `fragmentos` → `aux(pos)` (recursión de pila)

```scala
def aux(pos: Int): Vector[Fragmento] =
  if (pos > ts.length - k) Vector.empty                 // caso base
  else ts.slice(pos, pos + k) +: aux(pos + 1)           // caso recursivo
```

**Caso base:** `pos > ts.length - k` devuelve `Vector.empty`. En ese punto ya no hay k palabras disponibles desde `pos`.

**Caso recursivo:** toma el fragmento de la posición `pos` y lo antepone (`+:`) al resultado de `aux(pos + 1)`.

**Por qué no es de cola:** después del llamado recursivo queda una operación pendiente (`+:`), así que cada llamado debe esperar el resultado del siguiente.

### Traza

Con `ts = Vector("a","b","c","d")` y `k = 2` (límite: `pos > 4 - 2 = 2`):

**Fase de expansión (la pila crece):**

```
aux(0)
= Vector(a,b) +: aux(1)
= Vector(a,b) +: (Vector(b,c) +: aux(2))
= Vector(a,b) +: (Vector(b,c) +: (Vector(c,d) +: aux(3)))
= Vector(a,b) +: (Vector(b,c) +: (Vector(c,d) +: Vector.empty))   // aux(3): 3 > 2, caso base
```

**Fase de contracción (la pila se resuelve):**

```
= Vector(a,b) +: (Vector(b,c) +: Vector(Vector(c,d)))
= Vector(a,b) +: Vector(Vector(b,c), Vector(c,d))
= Vector(Vector(a,b), Vector(b,c), Vector(c,d))
```

### Análisis

| Aspecto | Valor |
|---|---|
| Tipo de proceso | Recursivo (lineal), con operaciones pendientes |
| Llamados | t − k + 1 (más el del caso base) |
| Profundidad de pila | O(t − k + 1) |
| Tiempo | O((t − k + 1) · k), porque cada `slice` cuesta O(k) |
| `@tailrec` | No aplica |

El riesgo práctico es que, con documentos muy largos, la pila crece linealmente y podría producir `StackOverflowError`.

---

## 2. `ranking` → `aux(pendientes, top)` (recursión de cola)

```scala
@tailrec
def aux(pendientes: Vector[Medicion], top: Vector[Medicion]): Vector[Medicion] =
  if (pendientes.isEmpty) top                                    // caso base
  else {
    val m    = pendientes.head
    val top2 = if (m._3 >= umbral) insertar(m, top) else top
    aux(pendientes.tail, top2)                                   // llamado en cola
  }
```

**Caso base:** `pendientes.isEmpty` devuelve `top`, que ya contiene el resultado final acumulado.

**Caso recursivo:** procesa la primera medición pendiente. Si alcanza el umbral, la inserta ordenada en `top` y trunca a p elementos. Luego se llama con el resto de las pendientes.

**Por qué es de cola:** el llamado es lo último que se ejecuta y su resultado se devuelve tal cual. `top` actúa como acumulador, y por eso el compilador lo convierte en un ciclo y no consume pila.

### Funciones auxiliares que usa

- `antes(a, b)`: orden total por (−similitud, i, j). Mayor similitud va primero y los empates se rompen por posición.
- `insertar(m, top)`: usa `span` para separar los elementos que van antes de `m`, inserta `m` y aplica `take(p)`. Invariante: `top` siempre está ordenado y nunca tiene más de p elementos.

### Traza

Con `umbral = 0.3`, `p = 2` y
`ss = Vector((0,1,0.5), (0,2,0.2), (1,2,0.9), (2,3,0.4))`:

```
aux([(0,1,0.5), (0,2,0.2), (1,2,0.9), (2,3,0.4)], [])
```

| Paso | `pendientes` | `m` | ¿≥ 0.3? | `top` resultante |
|---|---|---|---|---|
| 1 | 4 mediciones | (0,1,0.5) | Sí | `[(0,1,0.5)]` |
| 2 | 3 mediciones | (0,2,0.2) | No, se descarta | `[(0,1,0.5)]` |
| 3 | 2 mediciones | (1,2,0.9) | Sí | `[(1,2,0.9), (0,1,0.5)]` |
| 4 | 1 medición | (2,3,0.4) | Sí, pero queda al final y `take(2)` lo corta | `[(1,2,0.9), (0,1,0.5)]` |
| 5 | vacío | — | Caso base | **devuelve** `[(1,2,0.9), (0,1,0.5)]` |

**Detalle del paso 3:** `span(x => antes(x, m))` evalúa `antes((0,1,0.5), (1,2,0.9))`, que es falso porque 0.5 < 0.9. Entonces `previos = []` y `resto = [(0,1,0.5)]`, y el resultado es `[m] ++ resto`.

**Detalle del paso 4:** ambos elementos de `top` van antes de `m` (0.9 > 0.4 y 0.5 > 0.4), así que `m` queda tercero y `take(2)` lo elimina.

Nótese que no hay fase de contracción: el resultado se construye al ir, y el caso base solo lo entrega.

### Análisis

| Aspecto | Valor |
|---|---|
| Tipo de proceso | Iterativo (estado completo en los parámetros) |
| Llamados | n + 1, con n = `ss.length` |
| Profundidad de pila | O(1) gracias a `@tailrec` |
| Tiempo | O(n · p), porque cada `insertar` recorre a lo sumo p elementos |
| Memoria extra | O(p), por el buffer acotado `top` |

---

## 3. `similitudesPar` (recursión en árbol, paralela)

```scala
def similitudesPar(hs: Vector[Huella], ps: Vector[Pareja],
                   corte: Int): Vector[Medicion] = {
  if (ps.length < corte || ps.length < 2) similitudes(hs, ps)   // caso base
  else {
    val (izq, der) = ps.splitAt(ps.length / 2)
    val (si, sd) = parallel(                                    // caso recursivo
      similitudesPar(hs, izq, corte),
      similitudesPar(hs, der, corte)
    )
    si ++ sd
  }
}
```

**Caso base:** tiene dos condiciones de parada, unidas con `||`:

1. `ps.length < corte`: quedan pocas parejas y crear más tareas costaría más de lo que se ahorra, así que se calcula todo en un solo hilo con `similitudes`.
2. `ps.length < 2`: un vector de 0 o 1 elementos no se puede partir en dos mitades más pequeñas. Esta condición evita una recursión infinita cuando `corte` es 0 o 1.

**Caso recursivo:** parte `ps` por la mitad con `splitAt` y resuelve las dos mitades con llamados recursivos a la misma función, ejecutados al mismo tiempo con `parallel`. Luego concatena `si ++ sd`, lo que conserva el orden original de `ps`. Las huellas `hs` se comparten entre las tareas sin problema porque son inmutables y solo se leen.

**Por qué no es de cola ni lleva `@tailrec`:**

- Hace **dos** llamados recursivos (recursión en árbol), y una función de cola solo puede hacer uno.
- Después de `parallel(...)` queda pendiente la operación `si ++ sd`, así que el llamado no está en posición de cola.

Esto es normal en dividir y vencer: la recursión en árbol es la que genera el paralelismo.

### Traza

Con `ps = Vector(p1, p2, p3, p4, p5, p6, p7, p8)` (8 parejas) y `corte = 3`:

**Fase de expansión (se parte el trabajo):**

```
similitudesPar([p1..p8])                  8 < 3? no  → se parte en 4 + 4
├── similitudesPar([p1..p4])              4 < 3? no  → se parte en 2 + 2
│   ├── similitudesPar([p1, p2])          2 < 3? sí  → caso base: similitudes([p1, p2])
│   └── similitudesPar([p3, p4])          2 < 3? sí  → caso base: similitudes([p3, p4])
└── similitudesPar([p5..p8])              4 < 3? no  → se parte en 2 + 2
    ├── similitudesPar([p5, p6])          2 < 3? sí  → caso base: similitudes([p5, p6])
    └── similitudesPar([p7, p8])          2 < 3? sí  → caso base: similitudes([p7, p8])
```

Las dos ramas de cada nivel corren en paralelo con `parallel`.

**Fase de contracción (se unen los resultados):**

```
nivel 2:  [m1, m2] ++ [m3, m4]   = [m1, m2, m3, m4]
          [m5, m6] ++ [m7, m8]   = [m5, m6, m7, m8]
nivel 1:  [m1, m2, m3, m4] ++ [m5, m6, m7, m8]
        = [m1, m2, m3, m4, m5, m6, m7, m8]
```

donde `mi` es la medición de la pareja `pi`. El resultado queda en el mismo orden que `ps`, igual que la versión secuencial.

### Análisis

| Aspecto | Valor |
|---|---|
| Tipo de proceso | Recursivo en árbol (dos llamados por nivel) |
| Hojas del árbol | Alrededor de m / corte, con m = `ps.length` |
| Llamados | 2L − 1, con L hojas (en el ejemplo: 4 hojas, 7 llamados) |
| Profundidad de pila | O(log(m / corte)), sin riesgo de desbordamiento |
| Trabajo total | El mismo que `similitudes`: una medición por pareja |
| Trabajo en el camino más largo | Una hoja (a lo sumo `corte` mediciones) más O(log m) uniones |
| `@tailrec` | No aplica |

Si `corte` es muy pequeño se crean demasiadas tareas y el costo de repartirlas supera el trabajo que se ahorra. Si es muy grande, quedan pocas hojas y se aprovechan menos los núcleos.

### Nota sobre las otras funciones paralelas

`huellasPar` (`c.length < 2`) e `indiceInvertidoPar` (`hs.length < 2`) tienen una guarda con forma de caso base, pero **no son recursivas**: parten el vector una sola vez y llaman a las versiones secuenciales (`huellas` e `indiceInvertido`) en cada mitad. `fusionar` tampoco es recursiva, porque recorre con `foldLeft`. Ninguna usa `@tailrec`.

---

## 4. Comparación

| | `fragmentos.aux` | `ranking.aux` | `similitudesPar` |
|---|---|---|---|
| Caso base | `pos > ts.length - k` → `Vector.empty` | `pendientes.isEmpty` → `top` | `ps.length < corte \|\| ps.length < 2` → `similitudes` |
| Llamados recursivos | 1 | 1 | 2 (en `parallel`) |
| Acumulador | No tiene | `top` | No tiene |
| Operación pendiente | `+:` | Ninguna | `++` |
| `@tailrec` | No | Sí | No |
| Pila | O(t − k + 1) | O(1) | O(log(m / corte)) |
| Proceso | Recursivo lineal | Iterativo | Recursivo en árbol (paralelo) |

`fragmentos.aux` se puede convertir en recursión de cola agregando un acumulador:

```scala
@tailrec
def aux(pos: Int, acc: Vector[Fragmento]): Vector[Fragmento] =
  if (pos > ts.length - k) acc
  else aux(pos + 1, acc :+ ts.slice(pos, pos + k))

aux(0, Vector.empty)
```

Con ese cambio pasaría a ser un proceso iterativo, igual que `ranking.aux`.