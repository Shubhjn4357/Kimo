package com.kimo.core.subtitles

import com.kimo.core.model.SubtitleCue

/**
 * Deterministic, fast on-device semantic keyword-to-emoji enricher for creator captions
 * (supports English + Hinglish creator vocabulary). Inserts at most 1–2 punchy emojis per
 * subtitle cue without duplicating existing emojis, and can cleanly strip them back out.
 */
object SubtitleEmojiEnricher {

    private val keywordEmojiPairs: List<Pair<Regex, String>> = listOf(
        // Fire / Viral / Energy
        Regex("\\b(fire|lit|viral|insane|crazy|epic|boom|explode|explosive|banger|dhamaka|zabardast)\\b", RegexOption.IGNORE_CASE) to "🔥",
        Regex("\\b(fast|quick|speed|instant|flash|boost|turbo|rapid|jaldi)\\b", RegexOption.IGNORE_CASE) to "⚡",
        Regex("\\b(launch|rocket|grow|growth|skyrocket|scale|level up)\\b", RegexOption.IGNORE_CASE) to "🚀",
        Regex("\\b(magic|sparkle|clean|glow|aesthetic|studio|cinematic|pro)\\b", RegexOption.IGNORE_CASE) to "✨",
        Regex("\\b(win|winner|best|champion|top|first|award|master)\\b", RegexOption.IGNORE_CASE) to "🏆",
        Regex("\\b(target|focus|exact|precise|goal|hit|nailed)\\b", RegexOption.IGNORE_CASE) to "🎯",
        Regex("\\b(100|perfect|exact|facts|true|real)\\b", RegexOption.IGNORE_CASE) to "💯",

        // Creator / Video / Audio / Tech
        Regex("\\b(camera|shoot|shot|film|filming|video|clip|reel|short|vlog)\\b", RegexOption.IGNORE_CASE) to "🎬",
        Regex("\\b(photo|picture|frame|thumbnail|cover|portrait)\\b", RegexOption.IGNORE_CASE) to "📸",
        Regex("\\b(edit|cut|trim|split|timeline|splice|montage)\\b", RegexOption.IGNORE_CASE) to "✂️",
        Regex("\\b(mic|voice|voiceover|podcast|speak|talk|audio|sound|sing)\\b", RegexOption.IGNORE_CASE) to "🎙️",
        Regex("\\b(music|beat|song|track|rhythm|bass|drum|vibe|dj)\\b", RegexOption.IGNORE_CASE) to "🎵",
        Regex("\\b(phone|mobile|app|screen|tap|click|swipe)\\b", RegexOption.IGNORE_CASE) to "📱",
        Regex("\\b(ai|smart|auto|neural|robot|future|gemini|tech)\\b", RegexOption.IGNORE_CASE) to "🤖",
        Regex("\\b(light|bright|idea|tip|hack|secret|trick)\\b", RegexOption.IGNORE_CASE) to "💡",

        // Money / Business / Work
        Regex("\\b(money|cash|rich|dollar|rupee|income|profit|earn|paid|price|cost|budget|paisa)\\b", RegexOption.IGNORE_CASE) to "💰",
        Regex("\\b(chart|views|reach|analytics|million|subs|followers|stats)\\b", RegexOption.IGNORE_CASE) to "📈",
        Regex("\\b(time|second|minute|hour|wait|clock|schedule|daily)\\b", RegexOption.IGNORE_CASE) to "⏱️",
        Regex("\\b(work|build|code|design|create|laptop|desk)\\b", RegexOption.IGNORE_CASE) to "💻",

        // Emotion & Reactions
        Regex("\\b(love|heart|favorite|pyaar|dil|amazing|beautiful|awesome)\\b", RegexOption.IGNORE_CASE) to "❤️",
        Regex("\\b(laugh|funny|lol|haha|joke|comedy|hilarious|maza)\\b", RegexOption.IGNORE_CASE) to "😂",
        Regex("\\b(wow|shock|mind|blown|unbelievable|crazy|omg)\\b", RegexOption.IGNORE_CASE) to "🤯",
        Regex("\\b(stop|warning|danger|mistake|never|wrong|avoid|don't)\\b", RegexOption.IGNORE_CASE) to "⚠️",
        Regex("\\b(yes|done|ready|check|fixed|solved|easy|simple|smooth)\\b", RegexOption.IGNORE_CASE) to "✅",
        Regex("\\b(cool|chill|smooth|slick|style|swag)\\b", RegexOption.IGNORE_CASE) to "😎",
        Regex("\\b(think|wonder|why|how|question|confused)\\b", RegexOption.IGNORE_CASE) to "🤔",
        Regex("\\b(clap|congrats|bravo|respect|salute)\\b", RegexOption.IGNORE_CASE) to "👏",
        Regex("\\b(look|watch|see|check out|eyes|notice)\\b", RegexOption.IGNORE_CASE) to "👀",

        // Lifestyle / Food / Travel / Fitness
        Regex("\\b(travel|trip|flight|world|city|explore|adventure|journey)\\b", RegexOption.IGNORE_CASE) to "✈️",
        Regex("\\b(coffee|chai|tea|morning|wake|cafe)\\b", RegexOption.IGNORE_CASE) to "☕",
        Regex("\\b(food|eat|taste|delicious|cook|recipe|pizza|burger|khana)\\b", RegexOption.IGNORE_CASE) to "🍽️",
        Regex("\\b(gym|workout|fit|fitness|strong|muscle|run|train)\\b", RegexOption.IGNORE_CASE) to "💪",
        Regex("\\b(sun|summer|day|golden|sunset|sky|beach)\\b", RegexOption.IGNORE_CASE) to "☀️",
        Regex("\\b(night|dark|moon|sleep|dream|late)\\b", RegexOption.IGNORE_CASE) to "🌙",
        Regex("\\b(car|drive|road|ride|bike|speed)\\b", RegexOption.IGNORE_CASE) to "🚗",
        Regex("\\b(party|celebrate|happy|birthday|festival|fun)\\b", RegexOption.IGNORE_CASE) to "🎉",
        Regex("\\b(subscribe|follow|share|like|comment|bell|link)\\b", RegexOption.IGNORE_CASE) to "👇"
    )

    private val managedEmojis: Set<String> = keywordEmojiPairs.map { it.second }.toSet()

    fun enrichCueText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return raw
        val cleaned = stripInsertedEmojis(trimmed)
        val matched = mutableListOf<String>()
        for ((regex, emoji) in keywordEmojiPairs) {
            if (regex.containsMatchIn(cleaned) && emoji !in matched) {
                matched += emoji
                if (matched.size >= 2) break
            }
        }
        return if (matched.isEmpty()) {
            cleaned
        } else {
            "$cleaned ${matched.joinToString("")}"
        }
    }

    fun stripInsertedEmojis(raw: String): String {
        var result = raw
        for (emoji in managedEmojis) {
            result = result.replace(emoji, "")
        }
        return result.replace(Regex("\\s{2,}"), " ").trim()
    }

    fun applyToCues(cues: List<SubtitleCue>, enable: Boolean): List<SubtitleCue> {
        return cues.map { cue ->
            val updatedOriginal = if (enable) enrichCueText(cue.originalText) else stripInsertedEmojis(cue.originalText)
            val updatedTranslated = cue.translatedText?.let { tr ->
                if (enable) enrichCueText(tr) else stripInsertedEmojis(tr)
            }
            cue.copy(
                originalText = updatedOriginal,
                translatedText = updatedTranslated
            )
        }
    }
}
