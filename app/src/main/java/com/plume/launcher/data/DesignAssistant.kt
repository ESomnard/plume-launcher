package com.plume.launcher.data

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.plume.launcher.engine.DesignChat
import com.plume.launcher.engine.DesignPatch
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.WallpaperStyle
import org.json.JSONObject

/** Un message du chat de design. [raw] = réponse JSON brute de l'IA, renvoyée telle quelle dans l'historique. */
data class ChatMessage(val fromUser: Boolean, val text: String, val changes: List<String> = emptyList(), val raw: String? = null)

/**
 * Le designer IA : envoie la description à Claude et récupère des réglages
 * structurés (sortie JSON contrainte par un schéma).
 */
class DesignAssistant(private val apiKey: String) {
    private val client: AnthropicClient by lazy { AnthropicOkHttpClient.builder().apiKey(apiKey).build() }

    class AssistantException(message: String, val unauthorized: Boolean = false) : Exception(message)

    /** Appel bloquant : à lancer hors du fil principal. */
    fun ask(history: List<ChatMessage>, request: String, current: String): DesignPatch {
        val b = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(16000L)
            .system(DesignChat.systemPrompt)
            .outputConfig(
                OutputConfig.builder()
                    .effort(OutputConfig.Effort.LOW)
                    .format(JsonOutputFormat.builder().schema(schema()).build())
                    .build()
            )
            // Si la requête est refusée par un filtre de sécurité, le serveur réessaie sur un autre modèle.
            .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
            .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
        history.takeLast(12).forEach { m ->
            if (m.fromUser) b.addUserMessage(m.text) else b.addAssistantMessage(m.raw ?: m.text)
        }
        b.addUserMessage("Design actuel : $current\n\nDemande : $request")

        val response = call { client.messages().create(b.build()) }

        if (response.stopReason().orElse(null) == StopReason.REFUSAL) {
            return DesignPatch(reply = "Je ne peux pas traiter cette demande. Décris plutôt l'ambiance ou les couleurs que tu veux pour ton accueil.")
        }
        val text = response.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
        return runCatching { parse(text) }.getOrElse { throw AssistantException("Réponse de l'IA illisible, réessaie.") }
    }

    /** Vérifie la clé : renvoie le nom du modèle accessible avec ce compte. Bloquant. */
    fun check(): String {
        formatProblem(apiKey)?.let { throw AssistantException(it) }
        return call { client.models().retrieve(MODEL).displayName() }
    }

    private fun <T> call(block: () -> T): T = try {
        block()
    } catch (e: UnauthorizedException) {
        throw AssistantException("Clé d'API refusée par Claude" + (e.apiMessage().orElse(null)?.let { " ($it)" } ?: "") + ". Reconnecte ton compte avec une nouvelle clé.", unauthorized = true)
    } catch (e: PermissionDeniedException) {
        throw AssistantException("Cette clé d'API n'a pas accès au modèle.")
    } catch (e: RateLimitException) {
        throw AssistantException("Trop de demandes d'un coup, réessaie dans un instant.")
    } catch (e: AnthropicServiceException) {
        throw AssistantException("Le service IA a répondu une erreur (${e.statusCode()}).")
    } catch (e: AnthropicIoException) {
        throw AssistantException("Pas de connexion internet.")
    }

    companion object {
        const val MODEL = "claude-opus-5-5"

        /** Repère les erreurs de copier-coller les plus courantes avant même d'appeler Claude. */
        fun formatProblem(key: String): String? = when {
            key.startsWith("sk-ant-oat") -> "C'est un jeton d'abonnement Claude (Claude.ai / Claude Code), pas une clé d'API : il ne marche pas dans les autres applis. Crée une clé d'API dans la console Claude (elle commence par sk-ant-api)."
            key.startsWith("sk-ant-admin") -> "C'est une clé d'administration. Il faut une clé d'API normale (sk-ant-api…)."
            !key.startsWith("sk-ant-") -> "Ça ne ressemble pas à une clé d'API Claude : elle doit commencer par sk-ant-api."
            key.any { it.isWhitespace() } -> "La clé contient des espaces ou des retours à la ligne : recopie-la d'un seul bloc."
            else -> null
        }

        private fun nullable(type: String, extra: Map<String, Any> = emptyMap()) =
            mapOf("anyOf" to listOf(mapOf("type" to type) + extra, mapOf("type" to "null")))

        private fun enumOf(values: List<Enum<*>>) = nullable("string", mapOf("enum" to values.map { it.name }))

        private val PROPS: Map<String, Any> = linkedMapOf(
            "reply" to mapOf("type" to "string"),
            "layout" to enumOf(DesignChat.aiLayouts),
            "wallpaper" to enumOf(DesignChat.aiWallpapers),
            "accent" to nullable("string"),
            "font" to enumOf(FontStyle.entries),
            "iconShape" to enumOf(IconShape.entries),
            "iconSize" to nullable("number"),
            "showLabels" to nullable("boolean"),
            "monochrome" to nullable("boolean"),
            "columns" to nullable("integer"),
            "clock" to enumOf(ClockStyle.entries),
            "clockSize" to nullable("number"),
            "dock" to enumOf(DockStyle.entries),
            "glass" to nullable("number"),
            "corner" to nullable("integer"),
            "effects" to enumOf(EffectLevel.entries),
            "leftHanded" to nullable("boolean"),
        )

        private fun schema(): JsonOutputFormat.Schema = JsonOutputFormat.Schema.builder()
            .putAdditionalProperty("type", JsonValue.from("object"))
            .putAdditionalProperty("properties", JsonValue.from(PROPS))
            .putAdditionalProperty("required", JsonValue.from(PROPS.keys.toList()))
            .putAdditionalProperty("additionalProperties", JsonValue.from(false))
            .build()

        fun parse(json: String): DesignPatch {
            val o = JSONObject(json.trim())
            fun str(k: String) = if (o.has(k) && !o.isNull(k)) o.getString(k) else null
            fun num(k: String) = if (o.has(k) && !o.isNull(k)) o.getDouble(k) else null
            fun bool(k: String) = if (o.has(k) && !o.isNull(k)) o.getBoolean(k) else null
            return DesignPatch(
                reply = str("reply").orEmpty(),
                layout = DesignChat.parseEnum<HomeLayout>(str("layout"))?.takeIf { it != HomeLayout.FREE },
                wallpaper = DesignChat.parseEnum<WallpaperStyle>(str("wallpaper"))?.takeIf { it != WallpaperStyle.PHOTO },
                accent = DesignChat.parseColor(str("accent")),
                font = DesignChat.parseEnum<FontStyle>(str("font")),
                iconShape = DesignChat.parseEnum<IconShape>(str("iconShape")),
                iconSize = num("iconSize")?.toFloat(),
                showLabels = bool("showLabels"),
                monochrome = bool("monochrome"),
                columns = num("columns")?.toInt(),
                clock = DesignChat.parseEnum<ClockStyle>(str("clock")),
                clockSize = num("clockSize")?.toFloat(),
                dock = DesignChat.parseEnum<DockStyle>(str("dock")),
                glass = num("glass")?.toFloat(),
                corner = num("corner")?.toInt(),
                effects = DesignChat.parseEnum<EffectLevel>(str("effects")),
                leftHanded = bool("leftHanded"),
            )
        }
    }
}
