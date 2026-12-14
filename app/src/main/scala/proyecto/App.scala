package proyecto

import Similitud._
import SimilitudPar._


object App {

  val ejemplo1: Corpus = Vector(
    ("d0", normalizar("el gato duerme en el sofa")),
    ("d1", normalizar("el gato duerme en la alfombra")),
    ("d2", normalizar("la lluvia moja el parque")))

  val ejemplo2: Corpus = Vector(
    ("e0", normalizar("la funcion recursiva termina cuando llega al caso base")),
    ("e1", normalizar("toda funcion recursiva termina cuando llega al caso base")),
    ("e2", normalizar("el paralelismo divide el trabajo en tareas independientes")),
    ("e3", normalizar("el paralelismo divide el trabajo en hilos independientes")))

  // parametros del experimento segun el enunciado

  val T = 500 // palabras por documento
  val V = 40 // vocabulario
  val K = 4 // tamaño de fragmento
  val UMBRAL = 0.05
  val TOPE = 20
  val CORTE = 128
  val TAMANOS: Vector[Int] = Vector(50, 100, 200, 400)

  // utilidades de medicion


  def tiempo[A](f: => A): Double = {
    val calentamiento = Vector.fill(5)(f) // corridas descartadas
    val medidas = Vector.fill(10) {
      val t0 = System.nanoTime()
      val resultado = f
      val t1 = System.nanoTime()
      (t1 - t0) / 1e6
    }
    medidas.sorted.apply(medidas.length / 2)
  }

  // Aceleracion como porcentaje de tiempo ahorrado: (seq - par) / seq * 100
  def aceleracion(seq: Double, par: Double): Double =
    (seq - par) / seq * 100.0

  def totalParejas(n: Int): Int = n * (n - 1) / 2

  // experimentos

  // Fraccion de parejas que sobrevive al indice para varios (v, k)
  def supervivencia(): Unit = {
    println("\n== Fraccion de parejas que sobrevive al indice (n = 50, t = 500) ==")
    println("    v   k  Candidatas  Totales  Fracción %")
    val combos = for {
      v <- Vector(30, 40, 60, 100)
      k <- Vector(3, 4, 5)
    } yield (v, k)
    combos.foreach { case (v, k) =>
      val hs = huellas(corpusAlAzar(50, T, v), k)
      val cand = parejasCandidatas(indiceInvertido(hs)).length
      val tot = totalParejas(50)
      println(f"$v%5d $k%3d $cand%11d $tot%8d ${100.0 * cand / tot}%11.1f")
    }
  }

  // Tabla 1
  def tablaDirecto(corpora: Vector[(Int, Corpus)]): Unit = {
    println(s"\n== Tabla 1: detectarDirecto vs detectarDirectoPar (corte = $CORTE) ==")
    println("    n   Sec (ms)   Par (ms)   Acel %")
    corpora.foreach { case (n, c) =>
      val s = tiempo(detectarDirecto(c, K, UMBRAL, TOPE))
      val p = tiempo(detectarDirectoPar(c, K, UMBRAL, TOPE, CORTE))
      println(f"$n%5d $s%10.1f $p%10.1f ${aceleracion(s, p)}%8.1f")
    }
  }

  // Tabla 2
  def tablaAlgoritmos(corpora: Vector[(Int, Corpus)]): Unit = {
    println("\n== Tabla 2: directo vs con índice (ambos secuenciales) ==")
    println("    n  Totales  Candidatas    Directo  Con índice")
    corpora.foreach { case (n, c) =>
      val cand = parejasCandidatas(indiceInvertido(huellas(c, K))).length
      val d = tiempo(detectarDirecto(c, K, UMBRAL, TOPE))
      val i = tiempo(detectarConIndice(c, K, UMBRAL, TOPE))
      println(f"$n%5d ${totalParejas(n)}%8d $cand%11d $d%10.1f $i%11.1f")
    }
  }

  // Tabla 3
  def tablaIndice(corpora: Vector[(Int, Corpus)]): Unit = {
    println(s"\n== Tabla 3: detectarConIndice vs detectarConIndicePar (corte = $CORTE) ==")
    println("    n   Sec (ms)   Par (ms)   Acel %")
    corpora.foreach { case (n, c) =>
      val s = tiempo(detectarConIndice(c, K, UMBRAL, TOPE))
      val p = tiempo(detectarConIndicePar(c, K, UMBRAL, TOPE, CORTE))
      println(f"$n%5d $s%10.1f $p%10.1f ${aceleracion(s, p)}%8.1f")
    }
  }

  // Cada etapa por separado
  def tablaEtapas(corpora: Vector[(Int, Corpus)]): Unit = {
    println("\n== Etapas por separado (secuencial / paralela, ms) ==")
    println("    n   huellas  huellasPar     simil   similPar    indice  indicePar")
    corpora.foreach { case (n, c) =>
      val hs = huellas(c, K)
      val ps = parejas(n)
      val h1 = tiempo(huellas(c, K))
      val h2 = tiempo(huellasPar(c, K))
      val s1 = tiempo(similitudes(hs, ps))
      val s2 = tiempo(similitudesPar(hs, ps, CORTE))
      val i1 = tiempo(indiceInvertido(hs))
      val i2 = tiempo(indiceInvertidoPar(hs))
      println(f"$n%5d $h1%9.1f $h2%11.1f $s1%9.1f $s2%10.1f $i1%9.1f $i2%10.1f")
    }
  }

  // Curva del corte
  def curvaCorte(corpora: Vector[(Int, Corpus)]): Unit = {
    val (n, c) = corpora.find(_._1 == 200).getOrElse(corpora.last)
    val seqD = tiempo(detectarDirecto(c, K, UMBRAL, TOPE))
    val seqI = tiempo(detectarConIndice(c, K, UMBRAL, TOPE))
    println(f"\n== Curva del corte (n = $n; sec directo = $seqD%.1f ms, sec índice = $seqI%.1f ms) ==")
    println("  corte  DirectoPar  IndicePar")
    Vector(2, 8, 32, 128, 512, 2048, 8192).foreach { corte =>
      val d = tiempo(detectarDirectoPar(c, K, UMBRAL, TOPE, corte))
      val i = tiempo(detectarConIndicePar(c, K, UMBRAL, TOPE, corte))
      println(f"$corte%7d $d%11.1f $i%10.1f")
    }
  }

  def desgloseAmdahl(corpora: Vector[(Int, Corpus)]): Unit = {
    val (n, c) = corpora.last
    val hs = huellas(c, K)
    val idx = indiceInvertido(hs)
    val ps = parejasCandidatas(idx)
    val ss = similitudes(hs, ps)

    val tH = tiempo(huellas(c, K))
    val tI = tiempo(indiceInvertido(hs))
    val tC = tiempo(parejasCandidatas(idx))
    val tS = tiempo(similitudes(hs, ps))
    val tR = tiempo(ranking(ss, UMBRAL, TOPE))
    val total = tH + tI + tC + tS + tR

    println(s"\n== Desglose de detectarConIndice (n = $n) ==")
    println("Etapa                       ms       %  Paralela?")
    Vector(
      ("huellas", tH, "si"),
      ("indiceInvertido", tI, "si (2 mitades)"),
      ("parejasCandidatas", tC, "NO"),
      ("similitudes", tS, "si"),
      ("ranking", tR, "NO")
    ).foreach { case (nombre, t, par) =>
      println(f"$nombre%-20s $t%9.1f ${100.0 * t / total}%7.1f $par%10s")
    }

    val nucleos = Runtime.getRuntime.availableProcessors
    val serial = (tC + tR) / total // fraccion que no se reparte
    val techo = 1.0 / (serial + (1.0 - serial) / nucleos)
    println(f"\nNucleos: $nucleos%d | fraccion secuencial s = $serial%.3f")
    println(f"Techo de Amdahl: 1 / (s + (1 - s) / N) = $techo%.2fx")
  }

  def benchmarks(): Unit = {
    // Un corpus por tamaño, compartido por todas las tablas
    val corpora: Vector[(Int, Corpus)] = TAMANOS.map(n => (n, corpusAlAzar(n, T, V)))
    println(s"Parametros: t = $T, v = $V, k = $K, umbral = $UMBRAL, p = $TOPE")
    println(s"Nucleos disponibles: ${Runtime.getRuntime.availableProcessors}")

    supervivencia()
    tablaDirecto(corpora)
    tablaAlgoritmos(corpora)
    tablaIndice(corpora)
    tablaEtapas(corpora)
    curvaCorte(corpora)
    desgloseAmdahl(corpora)
  }

  def ejemplos(): Unit = {
    println("Ejemplo 1, k = 3, umbral = 0.1")
    println("  directo:    " + detectarDirecto(ejemplo1, 3, 0.1, 10))
    println("  con indice: " + detectarConIndice(ejemplo1, 3, 0.1, 10))

    println("Ejemplo 2, k = 3, umbral = 0.1")
    println("  directo:    " + detectarDirecto(ejemplo2, 3, 0.1, 10))
    println("  con indice: " + detectarConIndice(ejemplo2, 3, 0.1, 10))

    println("Las versiones paralelas, con corte 2")
    println("  directo:    " + detectarDirectoPar(ejemplo2, 3, 0.1, 10, 2))
    println("  con indice: " + detectarConIndicePar(ejemplo2, 3, 0.1, 10, 2))
  }

  def main(args: Array[String]): Unit =
    if (args.contains("bench")) benchmarks() else ejemplos()
}
