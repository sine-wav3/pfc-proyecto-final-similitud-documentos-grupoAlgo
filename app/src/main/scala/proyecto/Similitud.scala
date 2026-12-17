package proyecto

import scala.util.Random
import scala.annotation.tailrec // tailrec implementado para cumplir el criterio de recursión de cola
// con la función ranking

/**
 * Detección de similitud entre documentos — versión secuencial.
 *
 * Cada documento se resume por el conjunto de sus fragmentos de k palabras
 * consecutivas, y dos documentos se comparan por el índice de Jaccard de esos
 * conjuntos. El índice invertido evita comparar las parejas que no comparten
 * ningún fragmento, cuya similitud es cero de antemano.
 *
 * Complete cada función. Las firmas y los tipos no se modifican.
 */
object Similitud {

  // Un fragmento es la secuencia de k palabras consecutivas.
  type Fragmento = Vector[String]

  // Un documento es una pareja con el id y sus palabras normalizadas.
  type Documento = (String, Vector[String])
  type Corpus = Vector[Documento]

  // La huella de un documento es el conjunto de sus fragmentos.
  type Huella = Set[Fragmento]

  // El indice invertido asocia a cada fragmento los documentos en los que
  // aparece, identificados por su posicion en el corpus.
  type Indice = Map[Fragmento, Set[Int]]

  // Una pareja de documentos, siempre con i < j, y una pareja medida.
  type Pareja = (Int, Int)
  type Medicion = (Int, Int, Double)

  // ---------------------------------------------------------------------------
  // Generación de entradas (ya implementadas, no se modifican)
  // ---------------------------------------------------------------------------

  val random = new Random()

  def documentoAlAzar(id: String, t: Int, v: Int): Documento =
    (id, Vector.fill(t)("p" + random.nextInt(v)))

  def corpusAlAzar(n: Int, t: Int, v: Int): Corpus =
    Vector.tabulate(n)(i => documentoAlAzar("D" + i, t, v))

  def copiaParcial(d: Documento, id: String, f: Double, v: Int): Documento = {
    val tomadas = (d._2.length * f).toInt
    (id, d._2.take(tomadas) ++
      Vector.fill(d._2.length - tomadas)("p" + random.nextInt(v)))
  }

  def corpusConCopias(n: Int, t: Int, v: Int, c: Int, f: Double): Corpus = {
    val base = corpusAlAzar(n, t, v)
    base ++ Vector.tabulate(c)(i => copiaParcial(base(i), "C" + i, f, v))
  }

  // ---------------------------------------------------------------------------
  // Exploración de entradas (ya implementadas, no se modifican)
  // ---------------------------------------------------------------------------

  def idDoc(d: Documento): String = d._1
  def palabrasDoc(d: Documento): Vector[String] = d._2
  def largoDoc(d: Documento): Int = d._2.length

  // ---------------------------------------------------------------------------
  // Aquí empieza su trabajo
  // ---------------------------------------------------------------------------

  /**
   * Pasa el texto a minúsculas, convierte en separador todo carácter que no
   * sea letra o dígito y devuelve el vector de palabras no vacías.
   */
  def normalizar(texto: String): Vector[String] =
    texto.toLowerCase
      .replaceAll("[^\\p{L}\\p{N}]", " ")
      .split("\\s+")
      .filter(_.nonEmpty)
      .toVector

  /**
   * Los t - k + 1 fragmentos de k palabras consecutivas, en el orden en que
   * aparecen; el vector vacío si el documento tiene menos de k palabras.
   */
  def fragmentos(ts: Vector[String], k: Int): Vector[Fragmento] = {
    if (k <= 0 || ts.length < k) Vector.empty
    else {
      def aux(pos: Int): Vector[Fragmento] = {
        if (pos > ts.length - k) Vector.empty
        else {
          ts.slice(pos, pos + k) +: aux(pos + 1)
        }
      }

      aux(0)
    }
  }

  /** El conjunto de fragmentos del documento: un repetido cuenta una vez. */
  def huella(d: Documento, k: Int): Huella =
    fragmentos(palabrasDoc(d), k).toSet

  /** Una huella por documento del corpus, en el mismo orden. */
  def huellas(c: Corpus, k: Int): Vector[Huella] =
    c.map(d => huella(d, k))

  /**
   * Índice de Jaccard de dos huellas, el tamaño de la intersección sobre el de
   * la unión. Dos huellas vacías dan cero y no dividen por cero.
   */
  def jaccard(h1: Huella, h2: Huella): Double = {
    // Una Huella es un Set[Fragmento], asi que se usan operaciones de conjuntos.
    // El bloque { ... } permite varios pasos; su valor es el de la ultima linea.

    // Paso 1: |A inter B|. intersect deja los fragmentos que estan en las dos
    // huellas y size los cuenta. Es un val: se calcula una vez y no cambia.
    val comunes = h1.intersect(h2).size

    // Paso 2: |A union B| sin construir la union, por inclusion y exclusion:
    // |A union B| = |A| + |B| - |A inter B|. Al sumar los dos tamanos, los
    // fragmentos comunes se cuentan dos veces; por eso se restan una vez.
    val union = h1.size + h2.size - comunes

    // Paso 3: el resultado. El if / else es una expresion: devuelve un valor,
    // no hace falta return.
    //  - union == 0 solo pasa cuando las DOS huellas son vacias. El enunciado
    //    define J(vacio, vacio) = 0, y asi se evita dividir por cero.
    //  - toDouble es necesario: comunes y union son Int, y 2 / 4 entre enteros
    //    da 0. Con un operando Double la division es real y da 0.5.
    // Si solo una huella es vacia, comunes vale 0 y el resultado es 0.0 / n = 0.0.
    if (union == 0) 0.0 else comunes.toDouble / union
  }

  /** Las n (n - 1) / 2 parejas (i, j) con i < j, en orden. */
  def parejas(n: Int): Vector[Pareja] =
    // for con yield: NO es un ciclo imperativo, es una expresion que construye
    // una coleccion nueva. El compilador lo traduce a funciones de alto orden:
    //   (0 until n).toVector.flatMap(i => (i + 1 until n).map(j => (i, j)))
    // El map interno arma la fila de parejas de un i; el flatMap externo
    // concatena todas las filas en un solo vector.
    for {
      // i recorre 0, 1, ..., n - 1 (until no incluye a n). toVector hace que el
      // resultado del for sea un Vector, que es el tipo que pide la firma.
      i <- (0 until n).toVector
      // j empieza en i + 1, no en 0. Eso garantiza i < j, deja por fuera (i, i)
      // y evita generar la misma pareja al reves, (j, i), sin filtrar nada.
      j <- i + 1 until n
    } yield (i, j) // por cada combinacion de i y j se produce la pareja (i, j)
    // Orden del resultado: (0,1), (0,2), ..., (1,2), ... porque i avanza por
    // fuera y j por dentro. Con n = 0 o n = 1 los rangos quedan vacios y el
    // resultado es el vector vacio, sin necesidad de un caso especial.

  /** La similitud de cada pareja que se le pase, en el mismo orden. */
  def similitudes(hs: Vector[Huella], ps: Vector[Pareja]): Vector[Medicion] =
    // map es una funcion de alto orden: recibe una funcion y la aplica a cada
    // elemento de ps. Devuelve un vector nuevo del mismo tamano y en el mismo
    // orden, asi que hay exactamente una medicion por cada pareja recibida.
    //
    // La funcion que recibe map se escribe con reconocimiento de patrones:
    // case (i, j) separa la pareja en sus dos posiciones, en vez de usar
    // p._1 y p._2.
    //
    // Para cada pareja: hs(i) y hs(j) son las huellas de esos dos documentos,
    // jaccard las compara, y se arma la Medicion (i, j, similitud).
    //
    // No se sabe aqui si las parejas son todas o solo las candidatas: la funcion
    // mide las que le pasen. Por eso la usan las dos soluciones, la directa y
    // la del indice. Como cada medicion depende solo de su pareja, las parejas
    // se pueden repartir en mitades, que es lo que hace similitudesPar.
    ps.map { case (i, j) => (i, j, jaccard(hs(i), hs(j))) }

  /**
   * El mapa de cada fragmento al conjunto de documentos donde aparece, con los
   * documentos identificados por su posición en el vector de huellas.
   */
  def indiceInvertido(hs: Vector[Huella]): Indice = {
    // paso 1:aplanartodo en una lista de ocurrencias (fragmento, documento)
    //cada elementos dice "este fragmento aparece en este documento"
    val ocurrencias: Vector[(Fragmento, Int)] =
      for {
        (h, i) <- hs.zipWithIndex // zipwithindex convierte un vector en otro vector indexado que es
        // finalmente el id del documento que es la posicion en el corpus no hace falta
        // llevar la cuenta a mano con una variable
        g <- h.toVector // se uso tovector porque elfor tiene que devolver el mismo tipo de coleccion que el externo
        // su resultado lo fija el primer generador, "h" es un set y no se construya un set
        // intermedio de parejas por cada documento
      } yield (g, i) // produce la pareja fragmento-documento para cada fragmento de la huella

    // el paso dos agrupa las ocurrencias por fragmento, el resultado es un
    // maoa de fragmento a la lista de sus ocurrencias, todavia con la pareja
    // completa (fragmento, documento)
    ocurrencias
      .groupBy { case (g, _) => g } // agrupa segun el valor de f (fragmento)
      // paso tres incluye que por cada lista de ocurrencias se queda
      // solo con los identificadores de documento y los pasa a un conjunto
      //el resultado es el tipo Indice: Map[Fragmento, Set[Int]
      .map { case (g, ps) => g -> ps.map { case (_, i) => i }.toSet } //se queda con los ids y pasa a conjunto
  }

  /**
   * Las parejas que comparten al menos un fragmento, sin repetir y ordenadas.
   * Una misma pareja puede salir de varias entradas del índice.
   */
  def parejasCandidatas(idx: Indice): Vector[Pareja] = {
    // genera todas las parejas posibles de cada entrada del índice, si un
    // fragmento aparece en m documentos, esa entrada aporta m(m-1)/2 parejas
    val todas: Vector[Pareja] =
      for {
        // recorre los conjuntos de documentos de cada fragmento, las claves
        // (los fragmentos) no importan aquí, solo con quién aparece cada uno
        docs <- idx.values.toVector

        // Un fragmento que está en un solo documento no forma ninguna pareja
        // esta condición es una poda: descarta de entrada la mayoría de las
        // entradas del índice, que son de un solo documento
        if docs.size >= 2

        // un Set no tiene orden, al ordenar los identificadores se garantiza
        // que en cada pareja el primero sea menor que el segundo (i < j)
        ord = docs.toVector.sorted

        // "a" recorre las posiciones del vector ordenado (la primera
        // componente de la pareja)
        a <- ord.indices.toVector

        // "b" recorre solo las posiciones posteriores a "a" así nunca sale
        // (i, i), ni la misma pareja en los dos órdenes, (i, j) y (j, i).
        // "a + 1 until ord.length" se lee como (a + 1) until ord.length
        b <- (a + 1 until ord.length).toVector

        // la pareja de identificadores de documento (no de posiciones en "ord")
      } yield (ord(a), ord(b))
    // si dos documentos comparten varios fragmentos entonces su pareja salió una vez
    // por cada uno- "distinct" deja una sola. "sorted" ordena las tuplas por
    // (i, j) y hace que el resultado sea siempre el mismo, porque el orden en
    // que un map entrega sus valores no esta definido
    todas.distinct.sorted
  }

  /**
   * Las mediciones que alcanzan el umbral, de mayor a menor similitud y
   * truncadas a p. Los empates se rompen por posición, de modo que el
   * resultado no dependa del orden en que llegaron las mediciones.
   */
  def ranking(ss: Vector[Medicion], umbral: Double, p: Int): Vector[Medicion] = {
    // Relación de orden estricta: es true si `a` debe ir antes que `b` en el
    // ranking. Es el orden lexicográfico de la tupla (-similitud, i, j): primero
    // la mayor similitud, y si empatan, el menor i, y si también empatan, el
    // menor j. Como no hay dos mediciones con la misma pareja (i, j), el orden
    // es total y no quedan empates sin resolver.
    def antes(a: Medicion, b: Medicion): Boolean = {
      // Desarma cada medición en sus tres componentes: (i, j, similitud).
      val (i1, j1, s1) = a
      val (i2, j2, s2) = b
      s1 > s2 || (s1 == s2 && (i1 < i2 || (i1 == i2 && j1 < j2))) // orden lexiografico sobre la tupla
      // (-s, i, j)
    }

    // Este algoritmo es un insertion sort con el buffer acotado: en lugar de
    // ordenar todas las mediciones y luego cortar, mantiene siempre las mejores
    // p vistas hasta el momento. Así la memoria que se usa depende de p y no
    // del número de mediciones.
    def insertar(m: Medicion, top: Vector[Medicion]): Vector[Medicion] = {
      // Invariante: `top` siempre está ordenado según `antes` y nunca tiene
      // más de p elementos. `span` parte `top` en dos: `previos` es el prefijo
      // de elementos que van antes que m, y `resto` el resto, que va después.
      val (previos, resto) = top.span(x => antes(x, m))
      // Pone m justo entre los dos trozos, con lo que el vector sigue
      // ordenado. `take(p)` devuelve el tamaño al tope: si ya había p
      // elementos, sobra uno y se descarta el último, que es el peor. Si m es
      // peor que todos los demás, queda al final y se descarta él mismo.
      ((previos :+ m) ++ resto).take(p) // los elementos que van antes de m son prefijos
      // el take(p) mantiene el tamaño acotado
    }

    // `pendientes` es lo que falta por procesar y `top` es lo que ya se
    // resolvió con `insertar`. En el fondo esto podría haber sido un
    // `foldLeft`, pero se plantea como recursión explícita para facilitar las
    // trazas del informe de procesos: así se puede mostrar la pila de llamados
    // paso a paso.
    @tailrec
    def aux(pendientes: Vector[Medicion], top: Vector[Medicion]): Vector[Medicion] = {
      // Caso base: no quedan mediciones por procesar, así que `top` ya es el
      // ranking final.
      if (pendientes.isEmpty) top // caso base: no quedan mediciones
      else {
        // Toma la siguiente medición pendiente.
        val m = pendientes.head
        // Solo las que alcanzan el umbral entran al ranking (m._3 es su
        // similitud). Las demás se ignoran y `top` queda igual.
        val top2 = if (m._3 >= umbral) insertar(m, top) else top
        // Llamado recursivo con el resto de la lista. Es lo último que hace
        // la función (posición de cola), así que `@tailrec` lo convierte en un
        // ciclo y la pila no crece con el número de mediciones.
        aux(pendientes.tail, top2) // llamado en posición de cola
      }
    }
    // Arranca con todas las mediciones por procesar y el ranking vacío. El
    // resultado equivale a filtrar por umbral, ordenar con `antes` y tomar los
    // primeros p.
    aux(ss, Vector.empty[Medicion])
  }

  /** Solución directa: compara las n (n - 1) / 2 parejas. */
  def detectarDirecto(c: Corpus, k: Int, umbral: Double,
                      p: Int): Vector[Medicion] = {
    val hs = huellas(c, k)
    val ps = parejas(c.length)
    val ss = similitudes(hs, ps)

    ranking(ss, umbral, p)
  }

  /** Solución con índice: compara solo las parejas candidatas. */
  def detectarConIndice(c: Corpus, k: Int, umbral: Double,
                        p: Int): Vector[Medicion] = {
    val hs = huellas(c, k)
    val idx = indiceInvertido(hs)
    val ps = parejasCandidatas(idx)
    val ss = similitudes(hs, ps)

    ranking(ss, umbral, p)
  }
}
