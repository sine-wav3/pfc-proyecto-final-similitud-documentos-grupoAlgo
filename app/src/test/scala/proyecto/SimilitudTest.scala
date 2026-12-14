package proyecto

import org.scalatest.funsuite.AnyFunSuite
import org.junit.runner.RunWith
import org.scalatestplus.junit.JUnitRunner
import Similitud._

/**
 * Pruebas de contrato de la versión secuencial: una por función, con los
 * valores de los dos ejemplos del enunciado. No se modifican.
 *
 * La rúbrica pide además cinco casos propios por función, distintos de estos y
 * de los ejemplos del enunciado. Van al final de este archivo o en un archivo
 * nuevo de esta misma carpeta; las dos formas valen.
 */
@RunWith(classOf[JUnitRunner])
class SimilitudTest extends AnyFunSuite {

  val eps = 1e-9

  // Ejemplo 1 del enunciado, con las palabras ya normalizadas para que estas
  // pruebas no dependan unas de otras.
  val d0: Documento = ("d0", Vector("el", "gato", "duerme", "en", "el", "sofa"))
  val d1: Documento = ("d1", Vector("el", "gato", "duerme", "en", "la", "alfombra"))
  val d2: Documento = ("d2", Vector("la", "lluvia", "moja", "el", "parque"))
  val c1: Corpus = Vector(d0, d1, d2)

  // Ejemplo 2 del enunciado.
  val e0: Documento = ("e0", Vector("la", "funcion", "recursiva", "termina",
    "cuando", "llega", "al", "caso", "base"))
  val e1: Documento = ("e1", Vector("toda", "funcion", "recursiva", "termina",
    "cuando", "llega", "al", "caso", "base"))
  val e2: Documento = ("e2", Vector("el", "paralelismo", "divide", "el",
    "trabajo", "en", "tareas", "independientes"))
  val e3: Documento = ("e3", Vector("el", "paralelismo", "divide", "el",
    "trabajo", "en", "hilos", "independientes"))
  val c2: Corpus = Vector(e0, e1, e2, e3)

  //Normalizar prueba
  test("normalizar: baja a minúsculas y parte en palabras") {
    assert(normalizar("El Gato Duerme") == Vector("el", "gato", "duerme"))
  }

  //Fragmentos prueba
  test("fragmentos: son las ventanas consecutivas, en orden") {
    val ts = Vector("a", "b", "c", "d")
    assert(fragmentos(ts, 2) ==
      Vector(Vector("a", "b"), Vector("b", "c"), Vector("c", "d")))
  }

  //Huellas prueba
  test("huella: el ejemplo 1 tiene 4, 4 y 3 fragmentos") {
    assert(huella(d0, 3).size == 4)
    assert(huella(d1, 3).size == 4)
    assert(huella(d2, 3).size == 3)
  }
  test("huellas: hay una huella por documento") {
    assert(huellas(c1, 3).length == 3)
  }

  //jaccard prueba
  test("jaccard: ejemplo 2, las dos parejas dan 0.75 y 0.5") {
    assert(math.abs(jaccard(huella(e0, 3), huella(e1, 3)) - 0.75) < eps)
    assert(math.abs(jaccard(huella(e2, 3), huella(e3, 3)) - 0.5) < eps)
  }

<<<<<<< HEAD
  //Parejas prueba
=======
  // jaccard pruebas propuestas -----------------------------------------------
  // Las huellas se arman a mano para que estas pruebas dependan solo de jaccard.

  test("jaccard: dos comunes de cuatro fragmentos distintos dan 0.5") {
    val a: Huella = Set(Vector("a", "b"), Vector("b", "c"), Vector("c", "d"))
    val b: Huella = Set(Vector("b", "c"), Vector("c", "d"), Vector("d", "e"))
    assert(math.abs(jaccard(a, b) - 0.5) < eps)
  }

  test("jaccard: dos huellas iguales dan 1.0") {
    val a: Huella = Set(Vector("x", "y", "z"), Vector("y", "z", "w"))
    val b: Huella = Set(Vector("y", "z", "w"), Vector("x", "y", "z"))
    assert(jaccard(a, a) == 1.0)
    assert(jaccard(a, b) == 1.0)
  }

  test("jaccard: mismas palabras en otro orden no son el mismo fragmento") {
    val a: Huella = Set(Vector("a", "b"), Vector("b", "c"))
    val b: Huella = Set(Vector("b", "a"), Vector("c", "b"))
    assert(jaccard(a, b) == 0.0)
  }

  test("jaccard: con huellas vacías da 0.0 y no divide por cero") {
    val vacia: Huella = Set.empty
    val a: Huella = Set(Vector("a", "b"), Vector("b", "c"))
    assert(jaccard(vacia, vacia) == 0.0)
    assert(jaccard(a, vacia) == 0.0)
    assert(jaccard(vacia, a) == 0.0)
  }

  test("jaccard: una huella contenida en otra da |menor| / |mayor|") {
    val menor: Huella = Set(Vector("a", "b"))
    val mayor: Huella = Set(Vector("a", "b"), Vector("b", "c"), Vector("c", "d"))
    assert(math.abs(jaccard(menor, mayor) - 1.0 / 3.0) < eps)
  }

  test("jaccard: es simétrico, no importa el orden de los argumentos") {
    val a: Huella = Set(Vector("a"), Vector("b"), Vector("c"), Vector("d"))
    val b: Huella = Set(Vector("c"), Vector("d"), Vector("e"))
    assert(jaccard(a, b) == jaccard(b, a))
    assert(math.abs(jaccard(a, b) - 2.0 / 5.0) < eps)
  }

>>>>>>> cc4d806c8035624b2bb10fbb3ac38bd15387146e
  test("parejas: hay n (n - 1) / 2") {
    assert(parejas(5).length == 10)
  }

<<<<<<< HEAD
  //Similitudes prueba
=======
  // parejas pruebas propuestas -----------------------------------------------

  test("parejas: con cero o un documento no hay parejas") {
    assert(parejas(0) == Vector.empty)
    assert(parejas(1) == Vector.empty)
  }

  test("parejas: con dos documentos hay una sola pareja, (0, 1)") {
    assert(parejas(2) == Vector((0, 1)))
  }

  test("parejas: con cuatro documentos salen las seis, en orden") {
    assert(parejas(4) ==
      Vector((0, 1), (0, 2), (0, 3), (1, 2), (1, 3), (2, 3)))
  }

  test("parejas: toda pareja cumple 0 <= i < j < n") {
    val n = 7
    assert(parejas(n).forall { case (i, j) => 0 <= i && i < j && j < n })
  }

  test("parejas: no hay repetidas ni invertidas") {
    val ps = parejas(8)
    assert(ps.distinct.length == ps.length)
    assert(ps.forall { case (i, j) => !ps.contains((j, i)) })
  }

  test("parejas: la cantidad es n (n - 1) / 2 para varios n") {
    assert(Vector(3, 6, 10, 20).map(n => parejas(n).length) ==
      Vector(3, 15, 45, 190))
  }

>>>>>>> cc4d806c8035624b2bb10fbb3ac38bd15387146e
  test("similitudes: el ejemplo 1 da 1/3, 0 y 0") {
    val hs = huellas(c1, 3)
    val ms = similitudes(hs, parejas(3)).map(_._3)
    assert(math.abs(ms(0) - 2.0 / 6.0) < eps && ms(1) == 0.0 && ms(2) == 0.0)
  }

<<<<<<< HEAD
=======
  // similitudes pruebas propuestas -------------------------------------------
  // Las huellas se arman a mano para que estas pruebas no dependan de huellas.
  val hA: Huella = Set(Vector("a", "b"), Vector("b", "c"), Vector("c", "d"))
  val hB: Huella = Set(Vector("b", "c"), Vector("c", "d"), Vector("d", "e"))
  val hC: Huella = Set(Vector("x", "y"))
  val hsMano: Vector[Huella] = Vector(hA, hB, hC)

  test("similitudes: sin parejas no hay mediciones") {
    assert(similitudes(hsMano, Vector.empty) == Vector.empty)
  }

  test("similitudes: tres huellas a mano dan 0.5, 0 y 0") {
    assert(similitudes(hsMano, Vector((0, 1), (0, 2), (1, 2))) ==
      Vector((0, 1, 0.5), (0, 2, 0.0), (1, 2, 0.0)))
  }

  test("similitudes: respeta el orden en que llegan las parejas") {
    assert(similitudes(hsMano, Vector((1, 2), (0, 1))) ==
      Vector((1, 2, 0.0), (0, 1, 0.5)))
  }

  test("similitudes: solo mide las parejas que se le pasan") {
    assert(similitudes(hsMano, Vector((0, 2))) == Vector((0, 2, 0.0)))
  }

  test("similitudes: huellas iguales dan 1.0 y huellas vacías dan 0.0") {
    val vacia: Huella = Set.empty
    val hs: Vector[Huella] = Vector(hA, hA, vacia, vacia)
    assert(similitudes(hs, Vector((0, 1), (2, 3), (0, 2))) ==
      Vector((0, 1, 1.0), (2, 3, 0.0), (0, 2, 0.0)))
  }

  test("similitudes: con parejas(n) hay una medición por pareja, en el mismo orden") {
    val hs: Vector[Huella] = Vector(hA, hB, hC, hA, hB)
    val ms = similitudes(hs, parejas(5))
    assert(ms.length == 10)
    assert(ms.map(m => (m._1, m._2)) == parejas(5))
    assert(ms.filter(_._3 == 1.0).map(m => (m._1, m._2)) == Vector((0, 3), (1, 4)))
  }
>>>>>>> cc4d806c8035624b2bb10fbb3ac38bd15387146e
  // indiceInvertido prueba ---------------------------------------------------
  test("indiceInvertido: el fragmento inicial de d0 está en d0 y en d1") {
    val idx = indiceInvertido(huellas(c1, 3))
    assert(idx(Vector("el", "gato", "duerme")) == Set(0, 1))
  }

  // parejasCandidatas prueba -------------------------------------------------
  test("parejasCandidatas: en el ejemplo 2 quedan dos de seis") {
    val idx = indiceInvertido(huellas(c2, 3))
    assert(parejasCandidatas(idx) == Vector((0, 1), (2, 3)))
  }

  // Ranking prueba -----------------------------------------------------------
  test("ranking: ordena de mayor a menor y trunca a p") {
    val ms: Vector[Medicion] = Vector((0, 1, 0.4), (0, 2, 0.1), (1, 2, 0.9))
    assert(ranking(ms, 0.0, 10).map(_._3) == Vector(0.9, 0.4, 0.1))
    assert(ranking(ms, 0.0, 2).length == 2)
  }

  //Pruebas propuestas al final del archivo

  //Normalizar pruebas propuestas
  test("normalizar: palabras del documento d0") {
    assert(normalizar("El Gato Duerme En El Sofa") ==
      Vector("el", "gato", "duerme", "en", "el", "sofa"))
  }

  test("normalizar: palabras del documento d1") {
    assert(normalizar("El Gato Duerme En La Alfombra") ==
      Vector("el", "gato", "duerme", "en", "la", "alfombra"))
  }

  test("normalizar: palabras del documento d2") {
    assert(normalizar("La Lluvia Moja El Parque") ==
      Vector("la", "lluvia", "moja", "el", "parque"))
  }

  test("normalizar: conserva palabras repetidas de d0") {
    assert(normalizar("EL EL GATO") ==
      Vector("el", "el", "gato"))
  }

  test("normalizar: combina palabras de los tres documentos") {
    assert(normalizar("GATO LLUVIA PARQUE ALFOMBRA") ==
      Vector("gato", "lluvia", "parque", "alfombra"))
  }

  //Fragmentos pruebas propuestas

  test("fragmentos: ventanas de tamaño 3") {
    val ts = Vector("el", "gato", "duerme", "sofa")
    assert(fragmentos(ts, 3) ==
      Vector(Vector("el", "gato", "duerme"),
        Vector("gato", "duerme", "sofa")))
  }

  test("fragmentos: ventanas de tamaño 1") {
    val ts = Vector("la", "lluvia", "moja")
    assert(fragmentos(ts, 1) ==
      Vector(Vector("la"), Vector("lluvia"), Vector("moja")))
  }

  test("fragmentos: ventana igual al tamaño del vector") {
    val ts = Vector("el", "gato", "duerme")
    assert(fragmentos(ts, 3) ==
      Vector(Vector("el", "gato", "duerme")))
  }

  test("fragmentos: ventana mayor al tamaño del vector") {
    val ts = Vector("el", "gato")
    assert(fragmentos(ts, 4) == Vector.empty)
  }

  test("fragmentos: vector vacío") {
    val ts = Vector.empty[String]
    assert(fragmentos(ts, 2) == Vector.empty)
  }

  //Huellas pruebas propuestas

  test("huella: los fragmentos del documento d0 tienen tamaño 3") {
    assert(huella(d0, 3).forall(_.size == 3))
  }

  test("huella: los fragmentos del documento d1 tienen tamaño 2") {
    assert(huella(d1, 2).forall(_.size == 2))
  }

  test("huella: el documento d2 genera 2 fragmentos de tamaño 4") {
    assert(huella(d2, 4).size == 2)
  }

  test("huellas: genera tres huellas para el primer corpus") {
    val resultado = huellas(c1, 3)

    assert(resultado.size == 3)
  }

  test("huellas: genera cuatro huellas para el segundo corpus") {
    val resultado = huellas(c2, 3)

    assert(resultado.size == 4)
  }

  //Jaccard pruebas propuestas

  test("jaccard: una huella comparada consigo misma da 1") {
    assert(math.abs(jaccard(huella(d0, 3), huella(d0, 3)) - 1.0) < eps)
  }

  test("jaccard: dos huellas sin elementos comunes dan 0") {
    assert(jaccard(huella(d0, 3), huella(d2, 3)) == 0.0)
  }

  test("jaccard: compara una huella consigo misma") {
    val h = huella(d0, 3)

    assert(math.abs(jaccard(h, h) - 1.0) < eps)
  }

  test("jaccard: la similitud está entre 0 y 1") {
    val resultado = jaccard(huella(d0, 3), huella(d1, 3))

    assert(resultado >= 0.0 && resultado <= 1.0)
  }

  test("jaccard: comparar las huellas en orden inverso da el mismo resultado") {
    val resultado1 = jaccard(huella(d0, 3), huella(d1, 3))
    val resultado2 = jaccard(huella(d1, 3), huella(d0, 3))

    assert(math.abs(resultado1 - resultado2) < eps)
  }

  //Parejas pruebas propuestas

  test("parejas: con 3 elementos genera 3 parejas") {
    assert(parejas(3).size == 3)
  }

  test("parejas: con 4 elementos genera 6 parejas") {
    assert(parejas(4).size == 6)
  }

  test("parejas: con 2 elementos genera una pareja") {
    assert(parejas(2).size == 1)
  }

  test("parejas: con 1 elemento no genera parejas") {
    assert(parejas(1).isEmpty)
  }

  test("parejas: con 0 elementos no genera parejas") {
    assert(parejas(0).isEmpty)
  }

  //Similitudes pruebas propuestas

  test("similitudes: el segundo corpus genera tres parejas") {
    val hs = huellas(c1, 3)
    val ms = similitudes(hs, parejas(3))

    assert(ms.size == 3)
  }

  test("similitudes: una huella consigo misma tiene similitud 1") {
    val hs = huellas(c1, 3)
    val ps = Vector((0, 0))
    val ms = similitudes(hs, ps)

    assert(math.abs(ms.head._3 - 1.0) < eps)
  }

  test("similitudes: conserva el orden de las parejas") {
    val hs = huellas(c1, 3)
    val ps = Vector((1, 2), (0, 2), (0, 1))
    val ms = similitudes(hs, ps)

    assert(ms.map(m => (m._1, m._2)) == ps)
  }

  test("similitudes: calcula una sola pareja") {
    val hs = huellas(c1, 3)
    val ms = similitudes(hs, Vector((0, 1)))

    assert(ms.size == 1)
  }

  test("similitudes: un vector sin parejas produce resultado vacío") {
    val hs = huellas(c1, 3)
    val ms = similitudes(hs, Vector.empty)

    assert(ms.isEmpty)
  }

  //Detectar pruebas propuestas

  test("detectar: el ejemplo 2 reporta (0, 1) con 0.75 y (2, 3) con 0.5") {
    val r = detectarDirecto(c2, 3, 0.3, 5)
    assert(r.map(m => (m._1, m._2)) == Vector((0, 1), (2, 3)))
    assert(math.abs(r(0)._3 - 0.75) < eps && math.abs(r(1)._3 - 0.5) < eps)
  }

  test("detectar: las dos soluciones coinciden en los ejemplos") {
    assert(detectarDirecto(c1, 3, 0.2, 5) == detectarConIndice(c1, 3, 0.2, 5))
    assert(detectarDirecto(c2, 3, 0.3, 5) == detectarConIndice(c2, 3, 0.3, 5))
  }

  test("detectar: identifica documentos similares con umbral bajo") {
    val r = detectarDirecto(c1, 3, 0.1, 5)
    assert(r.nonEmpty)
    assert(r.forall(m => m._3 >= 0.1))
  }

  test("detectar: ambas implementaciones producen el mismo resultado en c1") {
    val directo = detectarDirecto(c1, 3, 0.1, 5)
    val indice = detectarConIndice(c1, 3, 0.1, 5)

    assert(directo == indice)
  }

  test("detectar: no encuentra parejas si el umbral es mayor que uno") {
    val r = detectarDirecto(c1, 3, 1.5, 5)
    assert(r.isEmpty)
  }

  // Ranking pruebas propuestas -----------------------------------------------

  test("ranking: filtra las que no alcanzan el umbral") {
    val ms: Vector[Medicion] = Vector((0, 1, 0.75), (0, 2, 0.2), (1, 2, 0.5), (2, 3, 0.1))
    assert(ranking(ms, 0.3, 10) == Vector((0, 1, 0.75), (1, 2, 0.5)))
  }

  test("ranking: el umbral es inclusivo (J >= tau)") {
    val ms: Vector[Medicion] = Vector((0, 1, 0.5), (0, 2, 0.25), (1, 2, 0.75))
    assert(ranking(ms, 0.5, 10) == Vector((1, 2, 0.75), (0, 1, 0.5)))
  }

  test("ranking: empates en similitud se desempatan por (i, j)") {
    val ms: Vector[Medicion] = Vector((1, 2, 0.5), (0, 2, 0.5), (0, 1, 0.5), (0, 3, 0.5))
    assert(ranking(ms, 0.0, 10) == Vector((0, 1, 0.5), (0, 2, 0.5), (0, 3, 0.5), (1, 2, 0.5)))
  }

  test("ranking: el resultado no depende del orden de entrada") {
    val ms: Vector[Medicion] = Vector((0, 1, 0.9), (0, 2, 0.5), (1, 2, 0.5), (2, 3, 0.7))
    assert(ranking(ms, 0.0, 10) == ranking(ms.reverse, 0.0, 10))
    assert(ranking(ms, 0.0, 10) == ranking(ms.sortBy(_._3), 0.0, 10))
  }

  test("ranking: trunca a p y conserva las mejores") {
    val ms: Vector[Medicion] = Vector((0, 1, 0.1), (0, 2, 0.9), (1, 2, 0.5), (2, 3, 0.7), (0, 3, 0.3))
    assert(ranking(ms, 0.0, 3) == Vector((0, 2, 0.9), (2, 3, 0.7), (1, 2, 0.5)))
  }

  // parejasCandidatas pruebas propuestas --------------------------------------
  test("parejasCandidatas: en el ejemplo 1 queda una de tres") {
    val idx = indiceInvertido(huellas(c1, 3))
    assert(parejasCandidatas(idx) == Vector((0, 1)))
  }

  test("parejasCandidatas: un corpus vacío no tiene parejas") {
    val idx = indiceInvertido(huellas(Vector.empty[Documento], 3))
    assert(parejasCandidatas(idx) == Vector.empty)
  }

  test("parejasCandidatas: un corpus de un solo documento no tiene parejas") {
    val c: Corpus = Vector(("d0", Vector("a", "b", "c", "d")))
    val idx = indiceInvertido(huellas(c, 2))
    assert(parejasCandidatas(idx) == Vector.empty)
  }

  test("parejasCandidatas: tres documentos iguales dan las tres parejas, sin repetir") {
    val d = Vector("a", "b", "c")
    val c: Corpus = Vector(("d0", d), ("d1", d), ("d2", d))
    val idx = indiceInvertido(huellas(c, 2))
    assert(parejasCandidatas(idx) == Vector((0, 1), (0, 2), (1, 2)))
  }

  test("parejasCandidatas: compartir palabras no basta, deben compartir fragmentos") {
    val c: Corpus = Vector(
      ("d0", Vector("a", "b", "c", "d")),
      ("d1", Vector("d", "c", "b", "a")))
    assert(parejasCandidatas(indiceInvertido(huellas(c, 2))) == Vector.empty)
  }

  // indiceInvertido pruebas propuestas ---------------------------------------}

  test("indiceInvertido: el segundo fragmento compartido de d0 y d1 está en ambos") {
    val idx = indiceInvertido(huellas(c1, 3))
    assert(idx(Vector("gato", "duerme", "en")) == Set(0, 1))
  }

  test("indiceInvertido: los fragmentos exclusivos apuntan a un solo documento") {
    val idx = indiceInvertido(huellas(c1, 3))
    assert(idx(Vector("en", "el", "sofa")) == Set(0))
    assert(idx(Vector("en", "la", "alfombra")) == Set(1))
    assert(idx(Vector("moja", "el", "parque")) == Set(2))
  }

  test("indiceInvertido: el ejemplo 1 tiene 9 fragmentos distintos") {
    // 4 + 4 + 3 fragmentos en las huellas, con 2 compartidos entre d0 y d1
    val idx = indiceInvertido(huellas(c1, 3))
    assert(idx.size == 9)
  }

  test("indiceInvertido: ejemplo 2, fragmento compartido y fragmentos propios") {
    val idx = indiceInvertido(huellas(c2, 3))
    assert(idx(Vector("funcion", "recursiva", "termina")) == Set(0, 1))
    assert(idx(Vector("la", "funcion", "recursiva")) == Set(0))
    assert(idx(Vector("toda", "funcion", "recursiva")) == Set(1))
  }

  test("indiceInvertido: ejemplo 2, d2 y d3 comparten sus cuatro primeros fragmentos") {
    val idx = indiceInvertido(huellas(c2, 3))
    assert(idx(Vector("el", "paralelismo", "divide")) == Set(2, 3))
    assert(idx(Vector("el", "trabajo", "en")) == Set(2, 3))
    assert(idx(Vector("trabajo", "en", "tareas")) == Set(2))
    assert(idx(Vector("trabajo", "en", "hilos")) == Set(3))
  }
}


