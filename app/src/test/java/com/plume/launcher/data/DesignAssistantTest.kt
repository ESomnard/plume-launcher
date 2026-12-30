package com.plume.launcher.data

import com.plume.launcher.model.IconColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignAssistantTest {

    /** Les modèles de secours (Claude 5.5 et avant) refusent un schéma qui a plus de 16 champs « valeur ou null ». */
    @Test
    fun schemaStaysUnderTheApiLimit() {
        val unions = DesignAssistant.PROPS.values.count { (it as Map<*, *>).containsKey("anyOf") }
        assertTrue("$unions champs", unions <= 16)
    }

    /** Claude 5.5 et avant peuvent changer la casse d'une valeur ; les inconnues sont ignorées. */
    @Test
    fun readsIconColorsWhateverTheCase() {
        assertEquals(IconColors.TINTED, DesignAssistant.parse("""{"reply":"ok","iconColors":"Tinted"}""").iconColors)
        assertNull(DesignAssistant.parse("""{"reply":"ok","iconColors":"RAINBOW"}""").iconColors)
        assertNull(DesignAssistant.parse("""{"reply":"ok","iconColors":null}""").iconColors)
    }

    /** Claude ne doit recevoir que ses vraies réponses, chacune juste après la demande de l'utilisateur. */
    @Test
    fun sendsOnlyRealExchanges() {
        fun me(t: String) = ChatMessage(true, t)
        fun plume(t: String) = ChatMessage(false, t)
        fun claude(t: String) = ChatMessage(false, t, raw = "json $t")
        val history = listOf(
            plume("connecté"), me("volcan"), claude("lave"),
            me("plus grand"), plume("erreur 529"),
            plume("design d'avant remis"), me("abandonné"),
            me("bleu"), claude("océan"),
        )
        assertEquals(listOf("volcan" to "json lave", "bleu" to "json océan"), DesignAssistant.exchanges(history))
        assertEquals(emptyList<Pair<String, String>>(), DesignAssistant.exchanges(listOf(plume("connecté"))))
        assertEquals(emptyList<Pair<String, String>>(), DesignAssistant.exchanges(emptyList()))
        val long = (1..10).flatMap { listOf(me("d$it"), claude("r$it")) }
        assertEquals((5..10).map { "d$it" to "json r$it" }, DesignAssistant.exchanges(long))
    }

    @Test
    fun explainsErrorsInPlainWords() {
        fun says(part: String, status: Int, code: String? = null, message: String? = null) {
            val text = DesignAssistant.explain(status, code, message)
            assertTrue(text, part in text)
        }
        says("plus de crédit", 400, message = "Your credit balance is too low to access the Anthropic API.")
        says("plus de crédit", 402)
        says("espace de travail", 400, message = "This API key is not scoped to a workspace.")
        says("30 jours", 400, message = "In order to access this model, your organization or workspace must have data retention enabled.")
        says("limite de dépenses", 429, code = "enforced_spend_limit_reached")
        says("limite de dépenses", 400, message = "You have reached your specified API usage limits.")
        says("d'un coup", 429)
        says("pas accès", 403)
        says("surchargé", 529)
        says("surchargé", 500)
        says("(418)", 418)
    }
}
