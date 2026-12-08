# Informe de corrección

Proyecto final: detección de similitud entre documentos.
Fundamentos de Programación Funcional y Concurrente.

Este informe argumenta que cada función entregada calcula lo que el enunciado
pide. Para cada una se da su especificación matemática, el programa y el
argumento. Al final están los casos de prueba.

La técnica depende de la forma del programa:

- Las funciones recursivas (`fragmentos`) y las que se apoyan en `map`
  (`huellas`, `similitudes`) se argumentan por **inducción estructural**.
- La función iterativa, escrita con recursión de cola (`ranking`), se argumenta
  con **estado, invariante y transformación**.
- Las funciones que son una composición de operaciones de colecciones
  (`normalizar`, `jaccard`, `parejas`, `indiceInvertido`, `parejasCandidatas`)
  se argumentan directamente, por la definición de cada operación.
- Las versiones paralelas se argumentan mostrando que dan **lo mismo que la
  secuencial**, cuya corrección ya está demostrada.

## 0. Notación y dos lemas

Un documento es $d = \langle id, ts \rangle$ con
$ts = \langle w_0, \ldots, w_{t-1} \rangle$. Su fragmento en la posición $i$ es

```math
g_i = \langle w_i, w_{i+1}, \ldots, w_{i+k-1} \rangle, \qquad 0 \leq i \leq t - k
```

y su huella es $H_k(d)$, el conjunto de sus fragmentos. Para un corpus
$C = \langle d_0, \ldots, d_{n-1} \rangle$ se escribe $H_i$ en lugar de
$H_k(d_i)$.

La concatenación de secuencias se escribe con el operador `++` de Scala, y
agregar un elemento al frente con `+:`.

Todas las funciones son puras: no leen ni modifican estado, de modo que el
valor de una expresión depende solo de sus argumentos. Esto se usa en todo el
informe para reemplazar una expresión por su valor (modelo de sustitución), y es
lo que permite evaluar dos expresiones en paralelo sin que el resultado cambie.

**Lema 1 (`map`).** Para toda secuencia $\langle a_0, \ldots, a_{m-1} \rangle$
y toda función $f$:

```math
\text{map}(\langle a_0, \ldots, a_{m-1} \rangle, f) = \langle f(a_0), \ldots, f(a_{m-1}) \rangle
```

*Demostración,* por inducción estructural sobre la secuencia, con la definición
recursiva de `map`:

```math
\text{map}(\langle \rangle, f) = \langle \rangle \qquad \text{map}(a \mathbin{+:} as, f) = f(a) \mathbin{+:} \text{map}(as, f)
```

- Caso base: $\text{map}(\langle \rangle, f) = \langle \rangle$, que es la
  secuencia de cero imágenes.
- Caso de inducción: si $\text{map}(as, f) = \langle f(a_1), \ldots, f(a_{m-1}) \rangle$
  (hipótesis), entonces
  $\text{map}(a_0 \mathbin{+:} as, f) = f(a_0) \mathbin{+:} \langle f(a_1), \ldots, f(a_{m-1}) \rangle$,
  que es lo que se quería.

De aquí sale que `map` conserva la longitud y el orden.

**Lema 2 (`map` y concatenación).** Para todo par de secuencias $xs$, $ys$:

```math
\text{map}(xs \mathbin{+\!\!+} ys, f) = \text{map}(xs, f) \mathbin{+\!\!+} \text{map}(ys, f)
```

Es consecuencia directa del lema 1: los dos lados son la secuencia de las
imágenes de los elementos de $xs$ seguidas de las de $ys$. Este lema es el que
sostiene toda la paralelización por mitades.

## 1. `normalizar`

### Especificación

Sea $texto$ una cadena. Un carácter es *alfanumérico* si es una letra o un
dígito. Una *palabra* de $texto$ es una secuencia maximal de caracteres
alfanuméricos consecutivos. El resultado debe ser la secuencia de las palabras
de $texto$, en el orden en que aparecen y pasadas a minúsculas. Ninguna es
vacía.

### Programa

```scala
def normalizar(texto: String): Vector[String] =
  texto.toLowerCase
    .replaceAll("[^\\p{L}\\p{N}]", " ")
    .split("\\s+")
    .filter(_.nonEmpty)
    .toVector
```

### Argumento

El programa es una composición de cinco pasos. Se sigue qué propiedad tiene la
cadena después de cada uno.

1. `toLowerCase` cambia cada letra mayúscula por su minúscula y deja igual los
   demás caracteres. No cambia cuáles posiciones son alfanuméricas, así que las
   palabras quedan en los mismos lugares.
2. `replaceAll` cambia por un espacio cada carácter que **no** es letra
   (`\p{L}`) ni dígito (`\p{N}`). Después de este paso la cadena solo tiene
   caracteres alfanuméricos y espacios, y las secuencias maximales de
   alfanuméricos son las mismas de antes.
3. `split("\\s+")` corta la cadena en cada secuencia maximal de espacios. Los
   trozos que quedan entre dos cortes son exactamente las secuencias maximales
   de alfanuméricos, es decir, las palabras, en orden.
4. `split` puede producir un trozo vacío en dos casos: cuando la cadena empieza
   por un separador y cuando la cadena completa es vacía. `filter(_.nonEmpty)`
   los quita, y no quita nada más porque toda palabra tiene al menos un
   carácter.
5. `toVector` solo cambia el tipo de la colección; conserva elementos y orden.

Por lo tanto el resultado es la secuencia de las palabras de $texto$ en
minúsculas, sin cadenas vacías.

**Observaciones.** Las letras con tilde y la `ñ` son letras para `\p{L}`, así
que se conservan: `normalizar("Función")` da `Vector("función")`. Una cadena
vacía, o una formada solo por signos, da el vector vacío.

## 2. `fragmentos`

### Especificación

Para $ts = \langle w_0, \ldots, w_{t-1} \rangle$ y $k \geq 1$:

```math
\text{Frag}(ts, k) = \langle g_0, g_1, \ldots, g_{t-k} \rangle \ \text{ si } t \geq k, \qquad \text{Frag}(ts, k) = \langle \rangle \ \text{ si } t < k
```

Son $t - k + 1$ fragmentos, en el orden en que aparecen.

### Programa

```scala
def fragmentos(ts: Vector[String], k: Int): Vector[Fragmento] = {
  if (k <= 0 || ts.length < k) Vector.empty
  else {
    def aux(pos: Int): Vector[Fragmento] = {
      if (pos > ts.length - k) Vector.empty
      else ts.slice(pos, pos + k) +: aux(pos + 1)
    }
    aux(0)
  }
}
```

Es recursión **lineal**: después del llamado recursivo queda pendiente la
operación `+:`, así que cada llamado espera en la pila al siguiente.

### Argumento

Si $t < k$, la condición externa devuelve el vector vacío, que es lo que dice la
especificación. Queda el caso $t \geq k$, donde el resultado es `aux(0)`.

Sea $F(pos) = \langle g_{pos}, g_{pos+1}, \ldots, g_{t-k} \rangle$ la secuencia
de los fragmentos que empiezan en $pos$ o después; es vacía cuando
$pos > t - k$. Se demuestra que

```math
\forall pos,\ 0 \leq pos \leq t - k + 1 : \text{aux}(pos) == F(pos)
```

`aux(pos)` trabaja sobre el sufijo de $ts$ que empieza en $pos$, de longitud
$t - pos$. La inducción es estructural sobre ese sufijo: el caso base es un
sufijo más corto que $k$, y el paso de inducción le agrega una palabra al
frente.

**Caso base:** el sufijo tiene menos de $k$ palabras, es decir $t - pos < k$, o
lo que es lo mismo $pos > t - k$.

```math
\text{aux}(pos) \rightarrow \text{if } (pos > t - k)\ \langle \rangle \text{ else } \ldots \rightarrow \langle \rangle
```

Por otro lado $F(pos) = \langle \rangle$ porque no hay fragmentos que empiecen
ahí. Entonces $\text{aux}(pos) == F(pos)$.

**Caso de inducción:** el sufijo que empieza en $pos$ tiene al menos $k$
palabras ($pos \leq t - k$) y se obtiene agregando la palabra $w_{pos}$ al
frente del sufijo que empieza en $pos + 1$. La hipótesis de inducción es
$\text{aux}(pos + 1) == F(pos + 1)$.

```math
\text{aux}(pos) \rightarrow ts.\text{slice}(pos, pos + k) \mathbin{+:} \text{aux}(pos + 1)
```

Como $pos + k \leq t$, el `slice` no se sale del vector y da exactamente
$\langle w_{pos}, \ldots, w_{pos+k-1} \rangle = g_{pos}$. Usando la hipótesis de
inducción:

```math
\rightarrow g_{pos} \mathbin{+:} F(pos + 1) = \langle g_{pos}, g_{pos+1}, \ldots, g_{t-k} \rangle = F(pos)
```

Por lo tanto $\text{aux}(pos) == F(pos)$.

**Conclusión.** Tomando $pos = 0$:

```math
\text{fragmentos}(ts, k) == \text{aux}(0) == F(0) == \langle g_0, \ldots, g_{t-k} \rangle == \text{Frag}(ts, k)
```

**Terminación.** En cada llamado $pos$ crece en 1 y la recursión se detiene
cuando $pos = t - k + 1$. Se hacen $t - k + 2$ llamados a `aux`.

## 3. `huella` y `huellas`

### Especificación

```math
H_k(d) = \{ g_i \mid 0 \leq i \leq t - k \} \qquad \text{Huellas}(C, k) = \langle H_k(d_0), \ldots, H_k(d_{n-1}) \rangle
```

### Programa

```scala
def huella(d: Documento, k: Int): Huella =
  fragmentos(palabrasDoc(d), k).toSet

def huellas(c: Corpus, k: Int): Vector[Huella] =
  c.map(d => huella(d, k))
```

### Argumento

**`huella`.** `palabrasDoc(d)` devuelve $ts$. Por la sección 2,
`fragmentos(ts, k)` es $\langle g_0, \ldots, g_{t-k} \rangle$. `toSet` construye
el conjunto de los elementos de esa secuencia, sin importar orden ni
repeticiones, que es $\{ g_i \mid 0 \leq i \leq t - k \} = H_k(d)$. Cuando
$t < k$ la secuencia es vacía y la huella es $\emptyset$.

**`huellas`.** Por el lema 1 con $f(d) = \text{huella}(d, k)$, y por la
corrección de `huella`:

```math
\text{huellas}(C, k) = \langle \text{huella}(d_0, k), \ldots, \text{huella}(d_{n-1}, k) \rangle = \langle H_k(d_0), \ldots, H_k(d_{n-1}) \rangle
```

Hay una huella por documento y en el mismo orden del corpus. Esto último
importa: el resto del programa identifica cada documento por su posición en este
vector.

### Propiedad 1: el tamaño de la huella

> Para un documento de $t \geq k$ palabras, $\lvert H_k(d) \rvert \leq t - k + 1$,
> con igualdad si y solo si el documento no repite ningún fragmento.

*Demostración.* Sea $I = \lbrace 0, 1, \ldots, t - k \rbrace$ el conjunto de
posiciones donde empieza un fragmento; tiene $t - k + 1$ elementos. Sea
$\varphi : I \to H_k(d)$ la función que a cada posición le asigna su fragmento,
$\varphi(i) = g_i$.

Por definición de la huella, $H_k(d)$ es la imagen de $\varphi$, así que
$\varphi$ es sobreyectiva. La imagen de una función sobre un conjunto finito no
tiene más elementos que su dominio:

```math
\lvert H_k(d) \rvert = \lvert \varphi(I) \rvert \leq \lvert I \rvert = t - k + 1
```

La igualdad se da exactamente cuando $\varphi$ es inyectiva, es decir, cuando
$i \neq j$ implica $g_i \neq g_j$. Eso es lo mismo que decir que el documento no
tiene dos fragmentos iguales en posiciones distintas. $\blacksquare$

Cuando $t < k$ no hay fragmentos y $\lvert H_k(d) \rvert = 0$.

En el programa la cota se ve en el paso de `fragmentos` a `toSet`: el vector
tiene $t - k + 1$ elementos y el conjunto pierde uno por cada repetición. En el
ejemplo 1 del enunciado, $d_0$ tiene $t = 6$ palabras y $k = 3$, la cota es 4 y
se alcanza porque sus cuatro fragmentos son distintos. En cambio el documento
`a b a b a` con $k = 2$ tiene cota 4, pero sus fragmentos son
$(a,b), (b,a), (a,b), (b,a)$ y la huella solo tiene 2.

## 4. `jaccard`

### Especificación

Para dos huellas $A$ y $B$, que son conjuntos finitos de fragmentos:

```math
J(A, B) = \frac{\lvert A \cap B \rvert}{\lvert A \cup B \rvert} \ \text{ si } A \cup B \neq \emptyset, \qquad J(\emptyset, \emptyset) = 0
```

### Programa

```scala
def jaccard(h1: Huella, h2: Huella): Double = {
  val comunes = h1.intersect(h2).size
  val union = h1.size + h2.size - comunes
  if (union == 0) 0.0 else comunes.toDouble / union
}
```

### Argumento

Hay que demostrar que $\forall A, B : \text{jaccard}(A, B) == J(A, B)$.

**Los valores intermedios.** Por la definición de `intersect` y de `size` en
`Set`:

```math
\text{comunes} = \lvert A \cap B \rvert
```

Por el principio de inclusión y exclusión, que vale para conjuntos finitos:

```math
\text{union} = \lvert A \rvert + \lvert B \rvert - \lvert A \cap B \rvert = \lvert A \cup B \rvert
```

Es decir, `union` vale el tamaño de la unión sin haberla construido.

**Caso 1:** $\text{union} = 0$. Entonces $A \cup B = \emptyset$. Como
$A \subseteq A \cup B$ y $B \subseteq A \cup B$, se sigue que
$A = B = \emptyset$. El programa devuelve `0.0` y la especificación dice
$J(\emptyset, \emptyset) = 0$. Coinciden, y no se llegó a dividir.

**Caso 2:** $\text{union} > 0$. El programa devuelve

```math
\frac{\text{comunes}}{\text{union}} = \frac{\lvert A \cap B \rvert}{\lvert A \cup B \rvert} = J(A, B)
```

El `toDouble` garantiza que la división sea real. Sin él, como
$\lvert A \cap B \rvert \leq \lvert A \cup B \rvert$, la división entera daría 0
en todos los casos salvo cuando $A = B$.

Los dos casos son excluyentes y cubren todas las entradas, porque `union` es un
tamaño y no puede ser negativo.

### Propiedades que se siguen

- **Rango:** como $0 \leq \lvert A \cap B \rvert \leq \lvert A \cup B \rvert$,
  se tiene $0 \leq J(A, B) \leq 1$.
- **Simetría:** la intersección y la suma son conmutativas, así que
  $J(A, B) = J(B, A)$.
- **Valor 1:** $J(A, B) = 1$ si y solo si $A = B$ y no son vacías.
- **Valor 0:** $J(A, B) = 0$ si y solo si $A \cap B = \emptyset$. Esta es la
  propiedad en la que se apoya el índice invertido (sección 8).

## 5. `parejas`

### Especificación

Para $n \geq 0$, el resultado es la secuencia, en orden lexicográfico y sin
repetidos, de los elementos del conjunto

```math
P(n) = \{ (i, j) \mid 0 \leq i < j < n \}
```

### Programa

```scala
def parejas(n: Int): Vector[Pareja] =
  for {
    i <- (0 until n).toVector
    j <- i + 1 until n
  } yield (i, j)
```

El compilador lo traduce a

```scala
(0 until n).toVector.flatMap(i => (i + 1 until n).map(j => (i, j)))
```

### Argumento

Para un $i$ fijo, por el lema 1 el `map` interno produce la fila

```math
\text{fila}(i) = \langle (i, i+1),\ (i, i+2),\ \ldots,\ (i, n-1) \rangle
```

que es vacía cuando $i + 1 \geq n$. Por la definición de `flatMap`, el resultado
es la concatenación de las filas en el orden en que se recorre $i$:

```math
\text{parejas}(n) = \text{fila}(0) \mathbin{+\!\!+} \text{fila}(1) \mathbin{+\!\!+} \cdots \mathbin{+\!\!+} \text{fila}(n-1)
```

**1. Todo lo que se genera está en $P(n)$.** Una pareja $(i, j)$ del resultado
sale de $\text{fila}(i)$, con $i$ en el rango $[0, n)$ y $j$ en el rango
$[i+1, n)$. Entonces $0 \leq i$, $i < j$ y $j < n$.

**2. Todo lo que está en $P(n)$ se genera.** Sea $(i, j) \in P(n)$. Como
$0 \leq i < n$, el `flatMap` pasa por ese $i$. Como $i + 1 \leq j < n$, el `map`
interno pasa por ese $j$ y produce $(i, j)$.

**3. No hay repetidos.** Los rangos no repiten valores: cada $i$ aparece una
sola vez en el recorrido externo y, para ese $i$, cada $j$ una sola vez en el
interno.

**4. El orden es lexicográfico.** Dentro de una fila el primer componente es
igual y el segundo crece. Entre filas, todas las parejas de $\text{fila}(i)$
quedan antes que las de $\text{fila}(i')$ cuando $i < i'$.

**Cantidad.** La fila $i$ tiene $n - 1 - i$ parejas, así que

```math
\lvert \text{parejas}(n) \rvert = \sum_{i=0}^{n-1} (n - 1 - i) = \sum_{m=0}^{n-1} m = \frac{n(n-1)}{2}
```

Para $n = 0$ y $n = 1$ la suma da 0 y el resultado es el vector vacío, que
coincide con $P(0) = P(1) = \emptyset$.

## 6. `similitudes`

### Especificación

Sean $hs = \langle H_0, \ldots, H_{n-1} \rangle$ un vector de huellas y
$ps = \langle p_0, \ldots, p_{m-1} \rangle$ un vector de parejas, con
$p_r = (i_r, j_r)$ y posiciones válidas en $hs$. El resultado es

```math
S(hs, ps) = \langle\ (i_0, j_0, J(H_{i_0}, H_{j_0})),\ \ldots,\ (i_{m-1}, j_{m-1}, J(H_{i_{m-1}}, H_{j_{m-1}}))\ \rangle
```

Es decir: una medición por pareja, en el mismo orden.

### Programa

```scala
def similitudes(hs: Vector[Huella], ps: Vector[Pareja]): Vector[Medicion] =
  ps.map { case (i, j) => (i, j, jaccard(hs(i), hs(j))) }
```

### Argumento

Sea $f$ la función anónima que recibe `map`:

```math
f((i, j)) = (i,\ j,\ \text{jaccard}(H_i, H_j)) = (i,\ j,\ J(H_i, H_j))
```

La segunda igualdad es la corrección de `jaccard` (sección 4). Por el lema 1,
que se demostró por inducción estructural sobre la secuencia:

```math
\text{similitudes}(hs, ps) = \text{map}(ps, f) = \langle f(p_0), \ldots, f(p_{m-1}) \rangle = S(hs, ps)
```

**Lo que se sigue.** El resultado tiene la misma longitud que $ps$ y conserva su
orden. Además, la medición de una pareja depende solo de esa pareja y no de las
demás. Junto con el lema 2, eso da

```math
\text{similitudes}(hs, xs \mathbin{+\!\!+} ys) = \text{similitudes}(hs, xs) \mathbin{+\!\!+} \text{similitudes}(hs, ys)
```

que es la igualdad que usa la versión paralela.

**Precondición.** Las posiciones de cada pareja deben ser válidas en $hs$. Se
cumple siempre en el proyecto, porque las parejas salen de `parejas(n)` o de
`parejasCandidatas`, y en ambos casos $0 \leq i < j < n$.

## 7. `indiceInvertido`

### Especificación

Para $hs = \langle H_0, \ldots, H_{n-1} \rangle$, el índice es el mapa cuyo
dominio es el conjunto de todos los fragmentos del corpus y que a cada uno le
asocia los documentos donde aparece:

```math
\text{dom}(I) = \bigcup_{i=0}^{n-1} H_i \qquad I[g] = \{ i \mid g \in H_i \}
```

### Programa

```scala
def indiceInvertido(hs: Vector[Huella]): Indice = {
  val ocurrencias: Vector[(Fragmento, Int)] =
    for {
      (h, i) <- hs.zipWithIndex
      g      <- h.toVector
    } yield (g, i)
  ocurrencias
    .groupBy { case (g, _) => g }
    .map { case (g, ps) => g -> ps.map { case (_, i) => i }.toSet }
}
```

### Argumento

**Paso 1: las ocurrencias.** `zipWithIndex` empareja cada huella con su
posición: $\langle (H_0, 0), \ldots, (H_{n-1}, n-1) \rangle$. El `for` recorre
cada una de esas parejas y, dentro, cada fragmento de la huella. Entonces
`ocurrencias` contiene exactamente las parejas del conjunto

```math
O = \{ (g, i) \mid 0 \leq i < n \ \land\ g \in H_i \}
```

y cada una aparece una sola vez, porque $H_i$ es un conjunto y no repite
fragmentos.

**Paso 2: agrupar.** `groupBy` construye un mapa cuyas llaves son los
fragmentos que aparecen como primera componente de alguna ocurrencia, y cuyo
valor para $g$ es el vector de las ocurrencias que tienen ese $g$. Las llaves
son entonces

```math
\{ g \mid \exists i : (g, i) \in O \} = \bigcup_{i=0}^{n-1} H_i = \text{dom}(I)
```

**Paso 3: quedarse con las posiciones.** Para cada llave $g$, el `map` interno
toma la segunda componente de cada ocurrencia del grupo y `toSet` las junta:

```math
\{ i \mid (g, i) \in O \} = \{ i \mid g \in H_i \} = I[g]
```

El dominio y los valores coinciden con la especificación, así que el mapa
calculado es $I$. Ningún conjunto del índice es vacío: una llave solo existe si
hay al menos una ocurrencia suya.

### El resultado no depende del orden

El índice se puede escribir como una unión, llave por llave, de los índices de
cada documento por separado. Sea $I_i$ el índice que solo conoce el documento
$i$, es decir, $I_i[g] = \lbrace i \rbrace$ para cada $g \in H_i$. Entonces

```math
I[g] = \bigcup_{i \,:\, g \in H_i} \{ i \} = I_0[g] \cup I_1[g] \cup \cdots \cup I_{n-1}[g]
```

tomando como $\emptyset$ el valor de una llave que no está. La unión de
conjuntos es **asociativa y conmutativa**, así que el resultado es el mismo sin
importar en qué orden se recorran las huellas ni cómo se agrupen. En particular
da igual construir el índice de una mitad, el de la otra, y unirlos: ese es el
argumento de corrección de `indiceInvertidoPar` (sección 11).

## 8. `parejasCandidatas`

### Especificación

Una pareja $(i, j)$ con $i < j$ es candidata si comparte al menos un fragmento.
El resultado es la secuencia, ordenada y sin repetidos, del conjunto

```math
\text{Cand}(I) = \{ (i, j) \mid i < j \ \land\ \exists g : \{ i, j \} \subseteq I[g] \}
```

### Programa

```scala
def parejasCandidatas(idx: Indice): Vector[Pareja] = {
  val todas: Vector[Pareja] =
    for {
      docs <- idx.values.toVector
      if docs.size >= 2
      ord = docs.toVector.sorted
      a <- ord.indices.toVector
      b <- (a + 1 until ord.length).toVector
    } yield (ord(a), ord(b))
  todas.distinct.sorted
}
```

### Argumento

Para una entrada del índice con conjunto de documentos $D = I[g]$, sea
$ord = \langle x_0 < x_1 < \cdots < x_{r-1} \rangle$ ese conjunto ordenado. Como
viene de un conjunto, sus elementos son distintos y el orden es estricto.

Los dos generadores internos recorren las posiciones $0 \leq a < b < r$. Es el
mismo esquema de `parejas` (sección 5), aplicado a las posiciones de $ord$, así
que produce todas las parejas $(x_a, x_b)$ con $a < b$, y cada una cumple
$x_a < x_b$. Es decir, de la entrada $g$ salen exactamente las parejas

```math
\{ (i, j) \mid i < j \ \land\ \{ i, j \} \subseteq I[g] \}
```

El filtro `if docs.size >= 2` solo evita trabajo: un conjunto con menos de dos
documentos no produce ninguna pareja de todas formas.

El `for` externo recorre todas las entradas del índice, de modo que `todas`
contiene la unión de esos conjuntos sobre todos los $g$, que es $\text{Cand}(I)$.
Una misma pareja puede aparecer varias veces, una por cada fragmento que
comparte. Por eso:

- `distinct` deja una sola copia de cada pareja, sin agregar ni quitar ninguna
  distinta.
- `sorted` las deja en orden lexicográfico.

El resultado es $\text{Cand}(I)$, ordenado y sin repetidos.

### Propiedad 2: una pareja que no es candidata tiene similitud cero

> Si $(i, j)$ no es candidata, entonces $J(H_i, H_j) = 0$.

*Demostración,* por contrarrecíproco. Se demuestra que si
$H_i \cap H_j \neq \emptyset$ entonces $(i, j)$ es candidata.

Supóngase que $H_i \cap H_j \neq \emptyset$ y sea $g$ un fragmento de esa
intersección. Como $g \in H_i$, por la definición del índice $i \in I[g]$. Como
$g \in H_j$, también $j \in I[g]$. Entonces
$\lbrace i, j \rbrace \subseteq I[g]$, que es la definición de candidata.

Por lo tanto, si $(i, j)$ **no** es candidata, $H_i \cap H_j = \emptyset$. En
ese caso $\lvert H_i \cap H_j \rvert = 0$ y, por la sección 4,

```math
J(H_i, H_j) = \frac{0}{\lvert H_i \cup H_j \rvert} = 0
```

o bien $J = 0$ directamente si las dos huellas son vacías. $\blacksquare$

El recíproco también vale: si $(i, j)$ es candidata, comparte un fragmento y
$J(H_i, H_j) > 0$. En resumen:

```math
(i, j) \in \text{Cand}(I) \iff J(H_i, H_j) > 0
```

## 9. `ranking`

### Especificación

Sea $ss$ un vector de mediciones con parejas distintas, $\tau$ el umbral y
$p \geq 1$ el tope. Se define sobre las mediciones el orden

```math
(i_1, j_1, s_1) \prec (i_2, j_2, s_2) \iff s_1 > s_2 \ \lor\ \big( s_1 = s_2 \land (i_1, j_1) <_{lex} (i_2, j_2) \big)
```

Es un orden total estricto: dos mediciones de parejas distintas siempre son
comparables, primero por similitud de mayor a menor y, si empatan, por la
pareja. Con ese orden se definen:

- $\text{Filt}_\tau(X)$: las mediciones de $X$ con similitud $s \geq \tau$.
- $\text{Ord}(X)$: los elementos de $X$ ordenados por $\prec$. Como el orden es
  total, esta secuencia es única.
- $\text{Top}_p(X)$: los primeros $p$ elementos de $\text{Ord}(X)$, o todos si
  hay menos.

La especificación es

```math
R(ss, \tau, p) = \text{Top}_p(\text{Filt}_\tau(ss))
```

### Programa

```scala
def ranking(ss: Vector[Medicion], umbral: Double, p: Int): Vector[Medicion] = {
  def antes(a: Medicion, b: Medicion): Boolean = {
    val (i1, j1, s1) = a
    val (i2, j2, s2) = b
    s1 > s2 || (s1 == s2 && (i1 < i2 || (i1 == i2 && j1 < j2)))
  }

  def insertar(m: Medicion, top: Vector[Medicion]): Vector[Medicion] = {
    val (previos, resto) = top.span(x => antes(x, m))
    ((previos :+ m) ++ resto).take(p)
  }

  @tailrec
  def aux(pendientes: Vector[Medicion], top: Vector[Medicion]): Vector[Medicion] = {
    if (pendientes.isEmpty) top
    else {
      val m = pendientes.head
      val top2 = if (m._3 >= umbral) insertar(m, top) else top
      aux(pendientes.tail, top2)
    }
  }

  aux(ss, Vector.empty[Medicion])
}
```

`antes(a, b)` es la traducción directa de $a \prec b$. `aux` es recursión de
cola: el llamado recursivo es lo último que se hace, y `@tailrec` obliga al
compilador a comprobarlo. Es un proceso iterativo, y se argumenta como tal.

### Lema 3: `insertar`

> Si $top = \text{Top}_p(X)$ y $m \notin X$, entonces
> $\text{insertar}(m, top) = \text{Top}_p(X \cup \lbrace m \rbrace)$.

*Demostración.* $top$ está ordenado por $\prec$. `span` lo parte en `previos`,
el prefijo más largo de elementos $x$ con $x \prec m$, y `resto`. Como $top$
está ordenado y el orden es total, todos los elementos de `resto` cumplen
$m \prec x$. Entonces `(previos :+ m) ++ resto` está ordenado y es
$\text{Ord}(top \cup \lbrace m \rbrace)$, y `take(p)` da
$\text{Top}_p(top \cup \lbrace m \rbrace)$.

Falta ver que
$\text{Top}_p(top \cup \lbrace m \rbrace) = \text{Top}_p(X \cup \lbrace m \rbrace)$.
Los elementos de $X$ que no están en $top$ tienen al menos $p$ elementos de $X$
antes que ellos. Agregar $m$ no les quita ninguno de esos, así que tampoco
entran en los primeros $p$ de $X \cup \lbrace m \rbrace$. Descartarlos antes o
después de insertar $m$ da lo mismo. $\blacksquare$

### Argumento del proceso iterativo

- **Estado:** $s = (pendientes, top)$.
- **Estado inicial:** $s_0 = (ss, \langle \rangle)$.
- **Estado final:** aquel en que $pendientes$ es vacío. La respuesta es $top$.
- **Invariante:** sea $proc$ el prefijo de $ss$ ya procesado, de modo que
  $ss = proc \mathbin{+\mkern-6mu+} pendientes$.

```math
\text{Inv}(pendientes, top) \equiv top = \text{Top}_p(\text{Filt}_\tau(proc))
```

- **Transformación:** con $m$ la cabeza de $pendientes$,

```math
\text{transformar}(m \mathbin{+:} resto,\ top) = (resto,\ top') \qquad top' = \text{insertar}(m, top) \text{ si } m_3 \geq \tau, \quad top' = top \text{ si no}
```

**1.** $\text{Inv}(s_0)$. Al inicio $proc = \langle \rangle$ y

```math
\text{Top}_p(\text{Filt}_\tau(\langle \rangle)) = \langle \rangle = top
```

**2.** La invariante se mantiene. Supóngase $\text{Inv}(m \mathbin{+:} resto, top)$,
con $X = \text{Filt}_\tau(proc)$ y $top = \text{Top}_p(X)$. El nuevo prefijo
procesado es $proc \mathbin{+\mkern-6mu+} \langle m \rangle$. Hay dos casos:

- Si $m_3 \geq \tau$: $\text{Filt}_\tau(proc \mathbin{+\mkern-6mu+} \langle m \rangle) = X \cup \lbrace m \rbrace$
  y, por el lema 3, $top' = \text{insertar}(m, top) = \text{Top}_p(X \cup \lbrace m \rbrace)$.
- Si $m_3 < \tau$: $\text{Filt}_\tau(proc \mathbin{+\mkern-6mu+} \langle m \rangle) = X$
  y $top' = top = \text{Top}_p(X)$.

En ambos casos vale $\text{Inv}(resto, top')$.

**3.** En el estado final $pendientes = \langle \rangle$, luego $proc = ss$ y la
invariante dice

```math
top = \text{Top}_p(\text{Filt}_\tau(ss)) = R(ss, \tau, p)
```

**4.** Terminación. En cada paso $pendientes$ pierde un elemento. Después de
$\lvert ss \rvert$ pasos queda vacío.

Por lo tanto $\text{ranking}(ss, \tau, p) == R(ss, \tau, p)$.

### Lo que se sigue

- **El resultado no depende del orden de entrada.** La especificación solo
  menciona el conjunto de mediciones que pasan el umbral, y $\text{Ord}$ de un
  conjunto es único. Dos vectores con las mismas mediciones en distinto orden
  dan el mismo ranking.
- **El umbral es inclusivo.** Una medición con $s = \tau$ entra.
- **El vector `top` nunca tiene más de $p$ elementos,** por el `take(p)` de
  `insertar`.

### Ejemplo

Con $\tau = 0$, $p = 3$ y
$ss = \langle (0,1,0.1), (0,2,0.9), (1,2,0.5), (2,3,0.7), (0,3,0.3) \rangle$:

| Paso | Medición $m$ | `top` después del paso |
|---|---|---|
| 0 | | vacío |
| 1 | $(0,1,0.1)$ | $(0,1,0.1)$ |
| 2 | $(0,2,0.9)$ | $(0,2,0.9),\ (0,1,0.1)$ |
| 3 | $(1,2,0.5)$ | $(0,2,0.9),\ (1,2,0.5),\ (0,1,0.1)$ |
| 4 | $(2,3,0.7)$ | $(0,2,0.9),\ (2,3,0.7),\ (1,2,0.5)$ |
| 5 | $(0,3,0.3)$ | $(0,2,0.9),\ (2,3,0.7),\ (1,2,0.5)$ |

En el paso 4 la inserción deja cuatro elementos y `take(3)` descarta
$(0,1,0.1)$. En el paso 5 la medición queda de cuarta y se descarta. En cada
fila se cumple la invariante: `top` son las tres mejores de las ya procesadas.

## 10. `detectarDirecto` y `detectarConIndice`

### Programa

```scala
def detectarDirecto(c: Corpus, k: Int, umbral: Double, p: Int): Vector[Medicion] = {
  val hs = huellas(c, k)
  val ps = parejas(c.length)
  val ss = similitudes(hs, ps)
  ranking(ss, umbral, p)
}

def detectarConIndice(c: Corpus, k: Int, umbral: Double, p: Int): Vector[Medicion] = {
  val hs = huellas(c, k)
  val idx = indiceInvertido(hs)
  val ps = parejasCandidatas(idx)
  val ss = similitudes(hs, ps)
  ranking(ss, umbral, p)
}
```

### Argumento

Las dos son composiciones de funciones ya demostradas. Sustituyendo cada `val`
por lo que vale, según las secciones 3 a 9, y con $M(X)$ el conjunto de las
mediciones $(i, j, J(H_i, H_j))$ de las parejas de $X$:

```math
\text{detectarDirecto}(C, k, \tau, p) = \text{Top}_p(\text{Filt}_\tau(M(P(n))))
```

```math
\text{detectarConIndice}(C, k, \tau, p) = \text{Top}_p(\text{Filt}_\tau(M(\text{Cand}(I))))
```

La primera es, palabra por palabra, la definición del ranking $R$ del enunciado:
las parejas $(i, j)$ con $i < j$ y $J(H_i, H_j) \geq \tau$, ordenadas de mayor a
menor y truncadas a $p$. La solución directa es correcta.

### Teorema: las dos soluciones producen el mismo ranking

> Para todo corpus $C$, todo $k \geq 1$, todo $p \geq 1$ y todo umbral
> $\tau > 0$:
> $\text{detectarDirecto}(C, k, \tau, p) == \text{detectarConIndice}(C, k, \tau, p)$.

*Demostración.* Basta ver que el conjunto de mediciones que pasa el filtro es el
mismo en las dos, porque después las dos aplican la misma función
$\text{Top}_p$, que solo depende de ese conjunto (sección 9).

$(\supseteq)$ Toda pareja candidata cumple $i < j$, luego
$\text{Cand}(I) \subseteq P(n)$ y $M(\text{Cand}(I)) \subseteq M(P(n))$. Lo que
pasa el filtro en la solución con índice también lo pasa en la directa.

$(\subseteq)$ Sea $(i, j, s)$ una medición de la solución directa que pasa el
filtro: $s = J(H_i, H_j) \geq \tau > 0$. Si $(i, j)$ no fuera candidata, por la
propiedad 2 se tendría $J(H_i, H_j) = 0$, lo que contradice $s > 0$. Entonces
$(i, j) \in \text{Cand}(I)$ y la medición está en $M(\text{Cand}(I))$, con el
mismo valor $s$ porque las dos soluciones usan las mismas huellas y la misma
función `jaccard`.

Por lo tanto

```math
\text{Filt}_\tau(M(P(n))) = \text{Filt}_\tau(M(\text{Cand}(I)))
```

y los dos rankings son iguales. $\blacksquare$

**Por qué se pide $\tau > 0$.** Con $\tau = 0$ el filtro deja pasar las parejas
de similitud cero, que la solución directa sí midió y la del índice descartó. En
el ejemplo 1 con $\tau = 0$ y $p = 5$, la directa reporta las tres parejas, dos
de ellas con similitud 0, y la del índice solo reporta $(0, 1)$. Para cualquier
umbral positivo coinciden.

## 11. Versiones paralelas

Cada versión paralela tiene que dar exactamente lo mismo que su versión
secuencial. Como la secuencial ya está demostrada, basta demostrar esa igualdad.

Todas usan `parallel(a, b)` del paquete `common`, que evalúa las dos expresiones
en hilos distintos y devuelve la pareja de sus valores. Como las funciones del
proyecto son puras, el valor de cada expresión no depende de cuándo ni en qué
hilo se evalúe:

```math
\text{parallel}(a, b) == (a, b)
```

Esa es la única propiedad de `parallel` que se usa en esta sección.

### 11.1 `huellasPar`

```scala
def huellasPar(c: Corpus, k: Int): Vector[Huella] = {
  if (c.length < 2) huellas(c, k)
  else {
    val (izq, der) = c.splitAt(c.length / 2)
    val (hi, hd) = parallel(huellas(izq, k), huellas(der, k))
    hi ++ hd
  }
}
```

Se demuestra que $\text{huellasPar}(C, k) == \text{huellas}(C, k)$.

- Si $n < 2$, el programa llama directamente a `huellas`.
- Si $n \geq 2$, `splitAt` parte el corpus de modo que
  $C = izq \mathbin{+\mkern-6mu+} der$. Por el lema 2 con $f(d) = \text{huella}(d, k)$:

```math
\text{huellas}(izq, k) \mathbin{+\!\!+} \text{huellas}(der, k) = \text{huellas}(izq \mathbin{+\!\!+} der, k) = \text{huellas}(C, k)
```

Se conserva el orden, porque la mitad izquierda se concatena antes que la
derecha.

### 11.2 `similitudesPar`

```scala
def similitudesPar(hs: Vector[Huella], ps: Vector[Pareja], corte: Int): Vector[Medicion] = {
  if (ps.length < corte || ps.length < 2) similitudes(hs, ps)
  else {
    val (izq, der) = ps.splitAt(ps.length / 2)
    val (si, sd) = parallel(
      similitudesPar(hs, izq, corte),
      similitudesPar(hs, der, corte))
    si ++ sd
  }
}
```

Se demuestra, por inducción fuerte sobre la longitud $m$ de $ps$, que

```math
\forall ps,\ \forall corte : \text{similitudesPar}(hs, ps, corte) == \text{similitudes}(hs, ps)
```

**Caso base:** $m < corte$ o $m < 2$. El programa llama directamente a
`similitudes`.

**Caso de inducción:** $m \geq corte$ y $m \geq 2$. La hipótesis es que la
igualdad vale para todo vector más corto que $m$. Las mitades tienen
$\lfloor m/2 \rfloor$ y $m - \lfloor m/2 \rfloor$ parejas. Como $m \geq 2$, las
dos cantidades son al menos 1 y, por lo tanto, las dos son estrictamente menores
que $m$. Se puede aplicar la hipótesis a ambas:

```math
si = \text{similitudes}(hs, izq) \qquad sd = \text{similitudes}(hs, der)
```

Y por la igualdad de la sección 6:

```math
si \mathbin{+\!\!+} sd = \text{similitudes}(hs, izq \mathbin{+\!\!+} der) = \text{similitudes}(hs, ps)
```

**Terminación.** La condición `ps.length < 2` es la que la garantiza para
cualquier valor de `corte`, incluso 0 o 1: sin ella, un vector de una sola
pareja con `corte = 1` se partiría en una mitad vacía y él mismo, y la recursión
no acabaría. Con ella, cada llamado recursivo recibe un vector estrictamente más
corto.

El valor de `corte` cambia cuántas tareas se crean, pero no el resultado.

### 11.3 `fusionar`

```scala
def fusionar(i1: Indice, i2: Indice): Indice =
  i2.foldLeft(i1) { case (acc, (g, docs)) =>
    acc.updated(g, acc.getOrElse(g, Set.empty[Int]) ++ docs)
  }
```

**Especificación.** Tomando como $\emptyset$ el valor de una llave que no está
en un mapa, la fusión $F$ de $I_1$ e $I_2$ es

```math
\text{dom}(F) = \text{dom}(I_1) \cup \text{dom}(I_2) \qquad F[g] = I_1[g] \cup I_2[g]
```

**Argumento.** `foldLeft` es un proceso iterativo: recorre las entradas de
$I_2$ una por una, con un acumulador que empieza en $I_1$. Sea $V$ el conjunto
de llaves de $I_2$ ya visitadas. La invariante es

```math
\text{Inv}(acc, V) \equiv acc[g] = I_1[g] \cup I_2[g] \ \text{ si } g \in V, \qquad acc[g] = I_1[g] \ \text{ si } g \notin V
```

- **Inicio:** $acc = I_1$ y $V = \emptyset$. Vale.
- **Paso:** al visitar la entrada $(g, docs)$ de $I_2$, con $docs = I_2[g]$, el
  nuevo valor de la llave es $acc[g] \cup docs$. Como las llaves de un mapa no
  se repiten, $g \notin V$ y por la invariante $acc[g] = I_1[g]$. El nuevo valor
  es $I_1[g] \cup I_2[g]$. `updated` no toca las demás llaves. Vale la
  invariante con $V \cup \lbrace g \rbrace$.
- **Final:** $V = \text{dom}(I_2)$. Para $g \in \text{dom}(I_2)$,
  $acc[g] = I_1[g] \cup I_2[g]$. Para las demás, $acc[g] = I_1[g]$, que también
  es $I_1[g] \cup I_2[g]$ porque $I_2[g] = \emptyset$.

El resultado es $F$. En particular, cuando un fragmento está en los dos mapas
queda con la unión de los dos conjuntos, que es lo que pide el enunciado, y no
con el valor de uno solo.

### 11.4 `indiceInvertidoPar`

```scala
def indiceInvertidoPar(hs: Vector[Huella]): Indice = {
  if (hs.length < 2) indiceInvertido(hs)
  else {
    val mitad = hs.length / 2
    val (izq, der) = hs.splitAt(mitad)
    val (ii, id) = parallel(
      indiceInvertido(izq),
      indiceInvertido(der).map { case (g, docs) => g -> docs.map(_ + mitad) })
    fusionar(ii, id)
  }
}
```

Se demuestra que $\text{indiceInvertidoPar}(hs) == \text{indiceInvertido}(hs)$.
Si $n < 2$ es inmediato. Para $n \geq 2$, sea $q$ el valor de `mitad`, con
$izq = \langle H_0, \ldots, H_{q-1} \rangle$ y
$der = \langle H_q, \ldots, H_{n-1} \rangle$.

**La mitad izquierda.** Las posiciones dentro de $izq$ coinciden con las del
corpus, así que por la sección 7:

```math
ii[g] = \{ i \mid 0 \leq i < q \ \land\ g \in H_i \}
```

**La mitad derecha.** El vector $der$ empieza en cero: su elemento en la
posición $i'$ es $H_{q + i'}$. Por la sección 7, el índice de $der$ es

```math
\text{indiceInvertido}(der)[g] = \{ i' \mid 0 \leq i' < n - q \ \land\ g \in H_{q + i'} \}
```

Esas son posiciones dentro de la mitad, no dentro del corpus. El `map` suma $q$
a cada una. Con el cambio de variable $i = q + i'$:

```math
id[g] = \{ q + i' \mid g \in H_{q + i'} \} = \{ i \mid q \leq i < n \ \land\ g \in H_i \}
```

**La fusión.** Por la sección 11.3:

```math
\text{fusionar}(ii, id)[g] = ii[g] \cup id[g] = \{ i \mid 0 \leq i < n \ \land\ g \in H_i \} = I[g]
```

y el dominio es la unión de los fragmentos de las dos mitades, que son todos los
del corpus. El mapa resultante es $I$.

Este es el mismo argumento de la sección 7: el índice es una unión, llave por
llave, de los índices de cada documento, y como la unión es asociativa y
conmutativa se puede agrupar por mitades.

**Por qué el desplazamiento es necesario.** Sin la suma de $q$, la mitad
derecha diría que sus fragmentos están en los documentos
$0, 1, \ldots, n - q - 1$, y al fusionar se mezclarían con los de la mitad
izquierda. En el ejemplo 1, con $q = 1$, el fragmento `(la, lluvia, moja)` de
$d_2$ quedaría asociado al documento 1. El programa seguiría compilando, porque
el tipo es el mismo `Set[Int]`.

### 11.5 `detectarDirectoPar` y `detectarConIndicePar`

```scala
def detectarDirectoPar(c: Corpus, k: Int, umbral: Double, p: Int, corte: Int): Vector[Medicion] = {
  val hs = huellasPar(c, k)
  val ps = parejas(c.length)
  val ss = similitudesPar(hs, ps, corte)
  ranking(ss, umbral, p)
}

def detectarConIndicePar(c: Corpus, k: Int, umbral: Double, p: Int, corte: Int): Vector[Medicion] = {
  val hs = huellasPar(c, k)
  val idx = indiceInvertidoPar(hs)
  val ps = parejasCandidatas(idx)
  val ss = similitudesPar(hs, ps, corte)
  ranking(ss, umbral, p)
}
```

Tienen la misma estructura de las secuenciales, cambiando tres funciones por su
versión paralela. Por las secciones 11.1, 11.2 y 11.4, cada `val` tiene el mismo
valor que en la versión secuencial:

```math
\text{huellasPar}(C, k) = \text{huellas}(C, k) \qquad \text{indiceInvertidoPar}(hs) = \text{indiceInvertido}(hs)
```

```math
\text{similitudesPar}(hs, ps, corte) = \text{similitudes}(hs, ps)
```

Sustituyendo iguales por iguales:

```math
\text{detectarDirectoPar}(C, k, \tau, p, corte) == \text{detectarDirecto}(C, k, \tau, p)
```

```math
\text{detectarConIndicePar}(C, k, \tau, p, corte) == \text{detectarConIndice}(C, k, \tau, p)
```

Junto con el teorema de la sección 10, para $\tau > 0$ las cuatro versiones
producen el mismo ranking.

## 12. Casos de prueba

Las pruebas están en `app/src/test/scala/proyecto/` y se ejecutan con
`./gradlew test`. En cada una el valor esperado se conoce de antemano.

Los corpus que se usan son los dos ejemplos del enunciado: $c_1$, con los tres
documentos del ejemplo 1, y $c_2$, con los cuatro del ejemplo 2, ambos con
$k = 3$.

### `normalizar`

| Caso | Entrada | Esperado |
|---|---|---|
| Minúsculas y separación | `"El Gato Duerme"` | `el`, `gato`, `duerme` |

### `fragmentos`

| Caso | Entrada | Esperado |
|---|---|---|
| Ventanas consecutivas en orden | `a b c d`, $k = 2$ | $(a,b),\ (b,c),\ (c,d)$ |

### `huella`

| Caso | Entrada | Esperado |
|---|---|---|
| Tamaño de las huellas del ejemplo 1 | $d_0$, $d_1$, $d_2$ con $k = 3$ | 4, 4 y 3 fragmentos |

### `huellas`

| Caso | Entrada | Esperado |
|---|---|---|
| Una huella por documento | $c_1$ con $k = 3$ | 3 huellas |

### `jaccard`

| Caso | Entrada | Esperado |
|---|---|---|
| Ejemplo 2 del enunciado | $(e_0, e_1)$ y $(e_2, e_3)$ | $0.75$ y $0.5$ |
| Solapamiento parcial | 3 y 3 fragmentos, 2 en común | $2/4 = 0.5$ |
| Huellas iguales | la misma huella, y la misma escrita en otro orden | $1.0$ |
| Mismas palabras, otro orden | $(a,b),(b,c)$ contra $(b,a),(c,b)$ | $0.0$ |
| Huellas vacías | ambas vacías, y una vacía en cada posición | $0.0$ |
| Una contenida en otra | 1 fragmento contra 3 que lo incluyen | $1/3$ |
| Simetría | 4 y 3 fragmentos, 2 en común, en los dos órdenes | $2/5$ en ambos |

### `parejas`

| Caso | Entrada | Esperado |
|---|---|---|
| Cantidad | $n = 5$ | 10 parejas |
| Sin parejas posibles | $n = 0$ y $n = 1$ | vector vacío |
| Mínimo no vacío | $n = 2$ | $(0,1)$ |
| Contenido y orden exactos | $n = 4$ | $(0,1), (0,2), (0,3), (1,2), (1,3), (2,3)$ |
| Condición de $P(n)$ | $n = 7$ | toda pareja cumple $0 \leq i < j < n$ |
| Sin repetidas ni invertidas | $n = 8$ | ninguna se repite y nunca están $(i,j)$ y $(j,i)$ a la vez |
| Cantidad para varios $n$ | $n = 3, 6, 10, 20$ | $3, 15, 45, 190$ |

### `similitudes`

Además del ejemplo 1, se usan tres huellas armadas a mano: $A$ y $B$ con 3
fragmentos cada una y 2 en común, y $C$ sin nada en común con ellas.

| Caso | Entrada | Esperado |
|---|---|---|
| Ejemplo 1 del enunciado | $c_1$ con las tres parejas | $1/3$, $0$ y $0$ |
| Sin parejas | vector de parejas vacío | vector vacío |
| Valores conocidos | $A, B, C$ con las tres parejas | $0.5$, $0.0$, $0.0$ |
| Orden de llegada | parejas $(1,2), (0,1)$ | mediciones en ese mismo orden |
| Solo lo pedido | pareja $(0,2)$ | una sola medición, $(0, 2, 0.0)$ |
| Extremos | huellas iguales y huellas vacías | $1.0$ y $0.0$ |
| Con `parejas(5)` | $A, B, C, A, B$ | 10 mediciones, mismas parejas, y $1.0$ solo en $(0,3)$ y $(1,4)$ |

### `indiceInvertido`

| Caso | Entrada | Esperado |
|---|---|---|
| Fragmento inicial compartido | $c_1$, `(el, gato, duerme)` | documentos 0 y 1 |
| Segundo fragmento compartido | $c_1$, `(gato, duerme, en)` | documentos 0 y 1 |
| Fragmentos exclusivos | $c_1$, el último fragmento de cada documento | un solo documento: 0, 1 y 2 |
| Tamaño del índice | $c_1$ | 9 fragmentos distintos ($4 + 4 + 3 - 2$) |
| Compartido y propios | $c_2$, fragmentos de $e_0$ y $e_1$ | el común en 0 y 1; el inicial de cada uno, solo en el suyo |
| Compartidos de la segunda pareja | $c_2$, fragmentos de $e_2$ y $e_3$ | los comunes en 2 y 3; los finales, solo en el suyo |

### `parejasCandidatas`

| Caso | Entrada | Esperado |
|---|---|---|
| Ejemplo 2 del enunciado | $c_2$ | $(0,1)$ y $(2,3)$: dos de seis |
| Ejemplo 1 del enunciado | $c_1$ | $(0,1)$: una de tres |
| Corpus vacío | ningún documento | vector vacío |
| Un solo documento | `a b c d`, $k = 2$ | vector vacío |
| Tres documentos iguales | `a b c` tres veces, $k = 2$ | $(0,1), (0,2), (1,2)$, sin repetir |
| Mismas palabras, otro orden | `a b c d` y `d c b a`, $k = 2$ | vector vacío |

### `ranking`

| Caso | Entrada | Esperado |
|---|---|---|
| Orden y truncamiento | similitudes $0.4, 0.1, 0.9$ | $0.9, 0.4, 0.1$; con $p = 2$ quedan dos |
| Filtro por umbral | $0.75, 0.2, 0.5, 0.1$ con $\tau = 0.3$ | $(0,1,0.75)$ y $(1,2,0.5)$ |
| Umbral inclusivo | $0.5, 0.25, 0.75$ con $\tau = 0.5$ | $(1,2,0.75)$ y $(0,1,0.5)$ |
| Empates | cuatro mediciones con $0.5$ | ordenadas por pareja: $(0,1), (0,2), (0,3), (1,2)$ |
| Independencia del orden | las mismas mediciones al derecho, al revés y ordenadas | el mismo ranking |
| Las mejores $p$ | $0.1, 0.9, 0.5, 0.7, 0.3$ con $p = 3$ | $(0,2,0.9), (2,3,0.7), (1,2,0.5)$ |

### `detectarDirecto` y `detectarConIndice`

| Caso | Entrada | Esperado |
|---|---|---|
| Ejemplo 2 del enunciado | $c_2$, $\tau = 0.3$, $p = 5$ | $(0,1)$ con $0.75$ y $(2,3)$ con $0.5$ |
| Las dos soluciones coinciden | $c_1$ con $\tau = 0.2$ y $c_2$ con $\tau = 0.3$ | el mismo ranking |

### Versiones paralelas

Cada prueba compara el resultado de la versión paralela con el de la
secuencial, que es la condición que pide el enunciado.

| Función | Entrada | Esperado |
|---|---|---|
| `huellasPar` | $c_1$ y $c_2$ | igual a `huellas` |
| `similitudesPar` | $c_2$ con `corte` 1 y 100 | igual a `similitudes`, en el mismo orden |
| `fusionar` | un fragmento en los dos índices y otro en uno solo | el común queda con la unión $\lbrace 0, 2 \rbrace$; fusionar con el vacío no cambia nada |
| `indiceInvertidoPar` | $c_1$ y $c_2$ | igual a `indiceInvertido` |
| `detectarDirectoPar` y `detectarConIndicePar` | $c_2$, $\tau = 0.3$, $p = 5$, `corte` 2 | las cuatro versiones dan el mismo ranking |
