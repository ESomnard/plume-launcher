package com.plume.launcher.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Petite calculatrice de la barre de recherche : « 12,5 x 4 », « (3+2)^2 »,
 * « 200 + 10 % », « 15 % de 80 ». Renvoie null si le texte n'est pas un calcul complet.
 */
object Calculator {

    fun evaluate(text: String): String? {
        val src = text.lowercase()
            .replace('×', '*').replace('·', '*').replace('÷', '/').replace(':', '/').replace('−', '-').replace(',', '.')
            .replace(Regex("(?<=[\\d)%])\\s*x\\s*(?=[\\d(])"), "*")
            .replace(Regex("(?<=%)\\s*de\\s*(?=[\\d(])"), "*")
            .filterNot { it.isWhitespace() || it == '\u202F' || it == '\u00A0' }
            .removeSuffix("=")
        // Il faut un vrai calcul : au moins un opérateur entre deux nombres, et rien d'autre.
        if (src.length > 60 || src.any { it !in "0123456789.+-*/^()%" }) return null
        if (!Regex("[\\d)%][+\\-*/^][\\d(.\\-]|\\d%$").containsMatchIn(src)) return null
        val value = runCatching { Parser(src).parse() }.getOrNull() ?: return null
        return format(value)
    }

    private fun format(v: BigDecimal): String? {
        val r = v.round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
        // Au-delà, l'affichage n'aurait plus de sens dans une barre de recherche.
        if (r.precision() - r.scale() > 15) return null
        val plain = r.setScale(maxOf(r.scale(), 0)).toPlainString()
        val sign = if (plain.startsWith("-")) "-" else ""
        val (int, dec) = plain.removePrefix("-").split('.').let { it[0] to it.getOrNull(1) }
        val grouped = int.reversed().chunked(3).joinToString("\u202F").reversed()
        return sign + grouped + (dec?.let { ",$it" } ?: "")
    }

    /** Descente récursive : somme → produit → signe → puissance → nombre, parenthèse ou pourcentage. */
    private class Parser(private val s: String) {
        private var i = 0

        /** Ce qu'on vient de lire est un pourcentage seul : « 200 + 10 % » ajoute 10 % de 200, comme sur un téléphone. */
        private var percent = false

        fun parse(): BigDecimal? {
            val v = sum()
            return if (i == s.length) v else null
        }

        private fun eat(c: Char): Boolean = (i < s.length && s[i] == c).also { if (it) i++ }

        private fun sum(): BigDecimal {
            var v = product()
            while (true) v = when {
                eat('+') -> v.add(share(v, product()))
                eat('-') -> v.subtract(share(v, product()))
                else -> return v
            }
        }

        private fun share(of: BigDecimal, part: BigDecimal) = if (percent) of.multiply(part) else part

        private fun product(): BigDecimal {
            var v = signed()
            while (true) {
                v = when {
                    eat('*') -> v.multiply(signed())
                    eat('/') -> v.divide(signed(), MathContext.DECIMAL64)
                    else -> return v
                }
                percent = false
            }
        }

        private fun signed(): BigDecimal = if (eat('-')) signed().negate() else if (eat('+')) signed() else power()

        private fun power(): BigDecimal {
            val base = atom()
            if (!eat('^')) return base
            val exp = signed().intValueExact()
            percent = false
            require(exp in -99..99)
            return base.pow(exp, MathContext.DECIMAL64)
        }

        private fun atom(): BigDecimal {
            var v = if (eat('(')) sum().also { require(eat(')')) } else {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                BigDecimal(s.substring(start, i))
            }
            percent = false
            while (eat('%')) { v = v.divide(BigDecimal(100)); percent = true }
            return v
        }
    }
}
