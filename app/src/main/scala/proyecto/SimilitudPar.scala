package proyecto

import common._
import Similitud._

/**
 * Detección de similitud entre documentos — versión paralela.
 *
 * Hay paralelismo de datos donde cada documento se resume por separado, y
 * paralelismo de tareas, dividir y vencer, donde se reparten las parejas por
 * comparar, que es donde está el grueso del trabajo.
 *
 * Complete cada función con `parallel` y `task` del paquete `common`. Las
 * firmas no se modifican, y cada versión paralela tiene que dar exactamente lo
 * mismo que su versión secuencial.
 */
object SimilitudPar {

  /** Resume las dos mitades del corpus en paralelo. */
  def huellasPar(c: Corpus, k: Int): Vector[Huella] = {
    // caso base pues con 0 o 1 documentos no hay nada que repartir
    // asi que usa la version secuencial para evitar tareas que costarian
    // mas que el trabajo
    if (c.length < 2) huellas(c, k)
    else {
      // parte el corpus en dos. suma uno a la parte derecha si es impar
      val (izq, der) = c.splitAt(c.length / 2)
      // evalua las dos expresiones al mismo tiempo y devuelve
      // sus resultados juntos en orden
      val (hi, hd) = parallel(huellas (izq, k), huellas(der, k))
      // cancatena izq y der para respetar el orden original del corpus
      hi ++ hd
    }
  }

  /**
   * Dividir y vencer sobre el vector de parejas: por debajo de `corte` se
   * resuelve secuencialmente, y por encima se parte en dos mitades que se
   * calculan en paralelo. El orden de las mediciones es el de `ps`.
   *
   * cada llamada recursiva vuelve a partir su mitad y se forma un arbol
   * de tareas cuyas hojas tienen menos de corte respecto a la pareja
   */
  def similitudesPar(hs: Vector[Huella], ps: Vector[Pareja],
                     corte: Int): Vector[Medicion] = {
    // caso base tiene dos razones para no seguir partiendo
    // 1. ps.length < corte, quedan pocas parejas y crear mas tareas
    // costaria mas de lo que se ahorra y por lo tanto se calcula todo
    // en un solo hilo
    // 2. ps.length < 2 protege contra una recursion infinita si el corte
    // es 0 o 1 -> un vector de alguno de esos dos tamaños no se puede partir
    // en dos mitades más pequeñas
    if (ps.length < corte || ps.length < 2) similitudes(hs, ps)
    else {
      val (izq, der) = ps.splitAt(ps.length / 2) // parte el vector a la mita
      // la mitad se resuelve con una llamada recursiva a la misma funcion
      // y las dos llamadas se recorren en paralelo. las huellas se comparten
      // entre tareas sin problema pues es inmutable y solo se lee
      val (si, sd) = parallel(
        similitudesPar(hs, izq, corte),
        similitudesPar(hs, der, corte)
        )
      // une los resultados en el mismo orden en que estaban las parejas
      // en ps (luego izquierda y derecha)
      si ++ sd
    }
  }

  /**
   * Une dos índices. Cuando un fragmento está en los dos, el conjunto
   * resultante es la unión de los dos conjuntos de documentos.
   * es una funcion secuencial y recorre todas las entradas i2 en un
   * solo hilo, por lo que limita la aceleracion de toda la construccion
   * del indice
   */
  def fusionar(i1: Indice, i2: Indice): Indice = {
    // empieza con una copia de i1 como acumulador y le va agregando
    // las entradas de i2 una por una
    i2.foldLeft(i1) { case (acc, (g, docs)) =>
    // si g ya estaba en el acumulador, se unen los dos conjuntos de
    // documentos
    // si no estaba, la funcion getOrElse da el conjunto vacio
    // y la union deja simplemente docs
    // los fragmentos que solo estan en i1 no se tocan
    acc.updated(g, acc.getOrElse(g, Set.empty[Int]) ++ docs)
  }
  }

  /**
   * Construye el índice de cada mitad en paralelo y los fusiona.
   *
   * Cuidado con las posiciones: la mitad derecha se indexa sobre un vector que
   * empieza en cero, así que sus documentos quedan desplazados respecto del
   * corpus completo, y nada en los tipos lo advierte.
   */
  def indiceInvertidoPar(hs: Vector[Huella]): Indice = {
    // caso base no hay nada que repartir
    if (hs.length < 2) indiceInvertido(hs)
    else{
      // posicion donde empieza la mitad derecha del vector original
      // tambien es la cantidad de documentos de la mitad izq
      val mitad = hs.length / 2
      val (izq, der) = hs.splitAt(mitad)
      val (ii, id) = parallel(
        // la mitad izq conserva sus posiciones (o a mitad -1)
        // asi que su indice ya es correcto tal como sale
        indiceInvertido(izq),
        // en la mitad derecha indiceInvertido numera los documentos
        // desde 0, pero en el corpus completo el primero está en posicion
        // mitad, por eso se le suma mitad a cada identificador
        // ejemplo: con cinco huellas, mitad = 2.
        // el documento 0 de la derecha es en realidad el 2. esta correcion
        // tambien corre dentro de la tarea paralela y no despues
        indiceInvertido(der).map {case (g, docs) => g -> docs.map(_ + mitad)}
      )
      // los dos indices ya usan posiciones del corpus completo, asi que
      // se pueden unir, este paso corre en un solo hilo
      fusionar(ii, id)
    }
  }

  /** La solución directa, con las huellas y las comparaciones en paralelo. */
  def detectarDirectoPar(c: Corpus, k: Int, umbral: Double, p: Int,
                         corte: Int): Vector[Medicion] = {
    //1. huellas de todos los documentos
    val hs = huellasPar(c, k)
    //2. todas las parejas con i < j se hace secuencial pues es muy barato
    // frente al resto
    val ps = parejas(c.length)
    //3. similitud de cada pareja: la etapa mas pesada que se hace  con
    // divide y venceras
    val ss = similitudesPar(hs, ps, corte)

    // 4. se queda con las que superar el umbral, las ordena de mayor a menor similitud
    // y deja las primeras p. es secuencial y es el valor que devuelve
    // la funcion
    ranking (ss, umbral, p)
  }

  /** La solución con índice, con las tres etapas en paralelo. */
  def detectarConIndicePar(c: Corpus, k: Int, umbral: Double, p: Int,
                           corte: Int): Vector[Medicion] = {
    //1 huellas de todos los documentos y es paralelismo de datos
    val hs = huellasPar(c, k)
    //2, a cada fragmento le asocia los documentos donde aparece (cada mitad
    // en paralelo con una fusion secuencial al final
    val idx = indiceInvertidoPar(hs)
    // 3. solo las parejas comparten al menos un fragmento y el resto
    // tiene similitud 0 y se descarta sin compararlas. es secuencial
    val ps = parejasCandidatas(idx)
    // similitud de parejas candidatas, repartida con divide y venceras
    val ss = similitudesPar(hs, ps, corte)
    // filtra por umbral, ordena y trunca a p elementos (secuencial)
    ranking(ss, umbral, p)
  }
}
