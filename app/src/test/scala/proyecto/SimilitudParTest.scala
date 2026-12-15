package proyecto

import org.scalatest.funsuite.AnyFunSuite
import org.junit.runner.RunWith
import org.scalatestplus.junit.JUnitRunner
import Similitud._
import SimilitudPar._

/**
 * Pruebas de contrato de la versión paralela: cada una compara contra la
 * versión secuencial, que es la condición que pide el enunciado.
 */
@RunWith(classOf[JUnitRunner])
class SimilitudParTest extends AnyFunSuite {

  val c1: Corpus = Vector(
    ("d0", Vector("el", "gato", "duerme", "en", "el", "sofa")),
    ("d1", Vector("el", "gato", "duerme", "en", "la", "alfombra")),
    ("d2", Vector("la", "lluvia", "moja", "el", "parque")))

  val c2: Corpus = Vector(
    ("e0", Vector("la", "funcion", "recursiva", "termina", "cuando", "llega",
      "al", "caso", "base")),
    ("e1", Vector("toda", "funcion", "recursiva", "termina", "cuando", "llega",
      "al", "caso", "base")),
    ("e2", Vector("el", "paralelismo", "divide", "el", "trabajo", "en",
      "tareas", "independientes")),
    ("e3", Vector("el", "paralelismo", "divide", "el", "trabajo", "en",
      "hilos", "independientes")))

  // Valores de corte que cubren los casos extremos: 0 y 1 reparten hasta
  // el final, 10000 no reparte nada
  val cortes: Vector[Int] = Vector(0, 1, 2, 3, 7, 50, 10000)

  test("huellasPar: da lo mismo que la secuencial") {
    assert(huellasPar(c1, 3) == huellas(c1, 3))
    assert(huellasPar(c2, 3) == huellas(c2, 3))
  }

  test("similitudesPar: da lo mismo que la secuencial, y conserva el orden") {
    val hs = huellas(c2, 3)
    val ps = parejas(c2.length)
    assert(similitudesPar(hs, ps, 1) == similitudes(hs, ps))
    assert(similitudesPar(hs, ps, 100) == similitudes(hs, ps))
  }

  test("fusionar: une los conjuntos del fragmento que está en los dos") {
    val g: Fragmento = Vector("a", "b")
    val h: Fragmento = Vector("c", "d")
    val i1: Indice = Map(g -> Set(0), h -> Set(1))
    val i2: Indice = Map(g -> Set(2))
    assert(fusionar(i1, i2) == Map(g -> Set(0, 2), h -> Set(1)))
    assert(fusionar(i1, Map()) == i1)
  }

  test("indiceInvertidoPar: da lo mismo que la secuencial en los ejemplos") {
    assert(indiceInvertidoPar(huellas(c1, 3)) == indiceInvertido(huellas(c1, 3)))
    assert(indiceInvertidoPar(huellas(c2, 3)) == indiceInvertido(huellas(c2, 3)))
  }

  test("detectar: las cuatro versiones coinciden") {
    val directo = detectarDirecto(c2, 3, 0.3, 5)
    assert(detectarConIndice(c2, 3, 0.3, 5) == directo)
    assert(detectarDirectoPar(c2, 3, 0.3, 5, 2) == directo)
    assert(detectarConIndicePar(c2, 3, 0.3, 5, 2) == directo)
  }

  // huellasPar

  test("huellasPar: un corpus vacío da un vector vacío") {
    assert(huellasPar(Vector.empty, 3) == Vector.empty[Huella])
  }

  test("huellasPar: un solo documento no se reparte y da su huella") {
    val uno: Corpus = Vector(c1(0))
    assert(huellasPar(uno, 3) == huellas(uno, 3))
    assert(huellasPar(uno, 3).head.size == 4)
  }

  test("huellasPar: conserva el orden del corpus y el tamaño de cada huella") {
    assert(huellasPar(c1, 3).map(_.size) == Vector(4, 4, 3))
    assert(huellasPar(c2, 3).map(_.size) == Vector(7, 7, 6, 6))
  }

  test("huellasPar: un documento con menos de k palabras da huella vacía") {
    val corto: Corpus = Vector(
      ("x", Vector("a", "b")),
      ("y", Vector("a", "b", "c")),
      ("z", Vector.empty[String]))
    assert(huellasPar(corto, 3) ==
      Vector(Set.empty[Fragmento], Set(Vector("a", "b", "c")), Set.empty[Fragmento]))
  }

  test("huellasPar: corpus aleatorio impar con fragmentos repetidos") {
    val c = corpusAlAzar(37, 60, 5)
    val hs = huellasPar(c, 2)
    assert(hs == huellas(c, 2))
    // |H| <= t - k + 1 = 59, y con vocabulario 5 hay repetidos de sobra.
    assert(hs.forall(_.size <= 59))
  }

  // similitudesPar
  test("similitudesPar: sin parejas devuelve el vector vacío") {
    val hs = huellas(c2, 3)
    assert(similitudesPar(hs, Vector.empty, 4) == Vector.empty[Medicion])
  }

  test("similitudesPar: una sola pareja con valor conocido") {
    val hs = huellas(c2, 3)
    assert(similitudesPar(hs, Vector((0, 1)), 1) == Vector((0, 1, 0.75)))
    assert(similitudesPar(hs, Vector((2, 3)), 5) == Vector((2, 3, 0.5)))
  }

  test("similitudesPar: las seis parejas de c2 tienen los valores del enunciado") {
    val hs = huellas(c2, 3)
    val ss = similitudesPar(hs, parejas(c2.length), 2)
    assert(ss.length == 6)
    assert(ss.filter(_._3 > 0) == Vector((0, 1, 0.75), (2, 3, 0.5)))
  }

  test("similitudesPar: el orden de las mediciones es el de las parejas") {
    val hs = huellas(c2, 3)
    val ps = parejas(c2.length)
    Vector(1, 2, 3, 100).foreach { corte =>
      assert(similitudesPar(hs, ps, corte).map(m => (m._1, m._2)) == ps)
    }
  }

  test("similitudesPar: corpus aleatorio, todos los cortes dan lo secuencial") {
    val c = corpusAlAzar(30, 80, 10)
    val hs = huellas(c, 2)
    val ps = parejas(c.length)
    val esperado = similitudes(hs, ps)
    cortes.foreach { corte =>
      assert(similitudesPar(hs, ps, corte) == esperado)
    }
  }

  // fusionar
  val g: Fragmento = Vector("a", "b")
  val h: Fragmento = Vector("c", "d")
  val m: Fragmento = Vector("e", "f")

  test("fusionar: dos índices vacíos dan un índice vacío") {
    assert(fusionar(Map(), Map()) == Map.empty[Fragmento, Set[Int]])
  }

  test("fusionar: un índice vacío a la izquierda deja el de la derecha") {
    val i2: Indice = Map(g -> Set(0, 1), h -> Set(2))
    assert(fusionar(Map(), i2) == i2)
  }

  test("fusionar: con claves disjuntas junta las dos entradas") {
    val i1: Indice = Map(g -> Set(0))
    val i2: Indice = Map(h -> Set(1), m -> Set(2))
    assert(fusionar(i1, i2) == Map(g -> Set(0), h -> Set(1), m -> Set(2)))
  }

  test("fusionar: conjuntos que se solapan se unen sin repetir") {
    val i1: Indice = Map(g -> Set(0, 1))
    val i2: Indice = Map(g -> Set(1, 2))
    assert(fusionar(i1, i2) == Map(g -> Set(0, 1, 2)))
  }

  test("fusionar: es conmutativa y asociativa") {
    val i1: Indice = Map(g -> Set(0), h -> Set(1))
    val i2: Indice = Map(g -> Set(2), m -> Set(3))
    val i3: Indice = Map(h -> Set(4), m -> Set(5))
    assert(fusionar(i1, i2) == fusionar(i2, i1))
    assert(fusionar(fusionar(i1, i2), i3) == fusionar(i1, fusionar(i2, i3)))
    assert(fusionar(fusionar(i1, i2), i3) ==
      Map(g -> Set(0, 2), h -> Set(1, 4), m -> Set(3, 5)))
  }

  // indiceInvertidoPar
  test("indiceInvertidoPar: sin huellas da un índice vacío") {
    assert(indiceInvertidoPar(Vector.empty) == Map.empty[Fragmento, Set[Int]])
  }

  test("indiceInvertidoPar: un solo documento apunta siempre a la posición 0") {
    val hs = huellas(Vector(c1(0)), 3)
    val idx = indiceInvertidoPar(hs)
    assert(idx == indiceInvertido(hs))
    assert(idx.keySet == hs.head)
    assert(idx.values.forall(_ == Set(0)))
  }

  test("indiceInvertidoPar: la mitad derecha de c1 queda con el desplazamiento correcto") {
    val idx = indiceInvertidoPar(huellas(c1, 3))
    // c1 tiene 3 documentos: la mitad derecha es {d1, d2}, desplazada en 1.
    assert(idx(Vector("el", "gato", "duerme")) == Set(0, 1))
    assert(idx(Vector("en", "la", "alfombra")) == Set(1))
    assert(idx(Vector("moja", "el", "parque")) == Set(2))
  }

  test("indiceInvertidoPar: valores conocidos de c2") {
    val idx = indiceInvertidoPar(huellas(c2, 3))
    assert(idx(Vector("el", "paralelismo", "divide")) == Set(2, 3))
    assert(idx(Vector("funcion", "recursiva", "termina")) == Set(0, 1))
    assert(idx(Vector("la", "funcion", "recursiva")) == Set(0))
    assert(idx(Vector("toda", "funcion", "recursiva")) == Set(1))
  }

  test("indiceInvertidoPar: corpus aleatorios de varios tamaños, pares e impares") {
    Vector(2, 3, 4, 5, 8, 9, 25).foreach { n =>
      val hs = huellas(corpusAlAzar(n, 50, 6), 2)
      val idx = indiceInvertidoPar(hs)
      assert(idx == indiceInvertido(hs))
      assert(idx.values.forall(_.forall(i => i >= 0 && i < n)))
    }
  }

  // detectarDirectoPar
  test("detectarDirectoPar: el ejemplo 1 del enunciado") {
    assert(detectarDirectoPar(c1, 3, 0.2, 5, 1) == Vector((0, 1, 2.0 / 6)))
  }

  test("detectarDirectoPar: el ejemplo 2 del enunciado, con varios cortes") {
    Vector(1, 2, 100).foreach { corte =>
      assert(detectarDirectoPar(c2, 3, 0.3, 5, corte) ==
        Vector((0, 1, 0.75), (2, 3, 0.5)))
    }
  }

  test("detectarDirectoPar: el tope p trunca el ranking") {
    assert(detectarDirectoPar(c2, 3, 0.3, 1, 2) == Vector((0, 1, 0.75)))
  }

  test("detectarDirectoPar: un umbral que nadie alcanza da ranking vacío") {
    assert(detectarDirectoPar(c2, 3, 0.8, 5, 2) == Vector.empty[Medicion])
    assert(detectarDirectoPar(Vector.empty, 3, 0.3, 5, 2) == Vector.empty[Medicion])
  }

  test("detectarDirectoPar: la copia parcial queda de primera") {
    // La copia C0 toma el 80 % inicial del documento 0 (índice 10 del corpus).
    val c = corpusConCopias(10, 200, 1000, 1, 0.8)
    val r = detectarDirectoPar(c, 4, 0.3, 5, 16)
    assert(r.head._1 == 0 && r.head._2 == 10)
    assert(r == detectarDirecto(c, 4, 0.3, 5))
  }

  // detectarConIndicePar
  test("detectarConIndicePar: el ejemplo 1 del enunciado") {
    assert(detectarConIndicePar(c1, 3, 0.2, 5, 1) == Vector((0, 1, 2.0 / 6)))
  }

  test("detectarConIndicePar: el ejemplo 2 del enunciado, con varios cortes") {
    Vector(1, 2, 100).foreach { corte =>
      assert(detectarConIndicePar(c2, 3, 0.3, 5, corte) ==
        Vector((0, 1, 0.75), (2, 3, 0.5)))
    }
  }

  test("detectarConIndicePar: sin parejas candidatas el ranking es vacío") {
    val disjuntos: Corpus = Vector(
      ("a", Vector("a", "b", "c")),
      ("b", Vector("d", "e", "f")))
    assert(detectarConIndicePar(disjuntos, 3, 0.1, 5, 1) == Vector.empty[Medicion])
    assert(detectarConIndicePar(Vector.empty, 3, 0.3, 5, 2) == Vector.empty[Medicion])
  }

  test("detectarConIndicePar: las tres copias parciales quedan de primeras") {
    // Con f = 0.9 y k = 4, cada copia tiene similitud cercana a 0,8.
    val c = corpusConCopias(12, 150, 1000, 3, 0.9)
    val r = detectarConIndicePar(c, 4, 0.3, 3, 16)
    assert(r.map(x => (x._1, x._2)).toSet == Set((0, 12), (1, 13), (2, 14)))
  }

  test("detectarConIndicePar: corpus aleatorio, coincide con las otras tres") {
    val c = corpusAlAzar(40, 100, 40)
    val esperado = detectarDirecto(c, 4, 0.05, 20)
    assert(detectarConIndice(c, 4, 0.05, 20) == esperado)
    cortes.foreach { corte =>
      assert(detectarDirectoPar(c, 4, 0.05, 20, corte) == esperado)
      assert(detectarConIndicePar(c, 4, 0.05, 20, corte) == esperado)
    }
  }
}