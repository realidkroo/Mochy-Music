package com.mochyy.mochymusic.ai

import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs

/**
 * Zero-download, 100% offline emotion and intent engine.
 * Reads natural sentences about feelings, situations, or the user's day,
 * understands negations and follow-up commands, and maps them to music moods + actions.
 */
object EmotionMoodEngine : LocalAiEngine {
    override val name: String = "Built-in Mood AI"

    val moods: List<MoodProfile> = listOf(
        MoodProfile(
            id = "comfort_healing",
            label = "Comfort & Healing",
            emoji = "💙",
            valence = -0.65f,
            energy = 0.25f,
            accentHex = 0xFF6BA5E7,
            description = "Warm, gentle tracks for heavy days, heartbreak, or when you need to exhale.",
            defaultPlaylistTitles = listOf("Gentle Landing", "After a Heavy Day", "Soft Comfort"),
            searchQueries = listOf("comforting soft songs for sad mood", "healing acoustic songs", "warm emotional indie ballad"),
            libraryKeywords = listOf("sad", "soft", "acoustic", "piano", "cry", "heart", "miss", "alone", "blue", "healing", "slow", "ballad", "tears", "hurt", "broken", "pain", "comfort"),
        ),
        MoodProfile(
            id = "calm_peaceful",
            label = "Calm & Peaceful",
            emoji = "🌿",
            valence = 0.25f,
            energy = 0.22f,
            accentHex = 0xFF68C3A3,
            description = "Unhurried, soothing soundscapes to quiet stress and reset your mind.",
            defaultPlaylistTitles = listOf("Quiet Reset", "Breathing Room", "Soft Evening Calm"),
            searchQueries = listOf("calm relaxing acoustic songs", "peaceful chill vibes music", "stress relief ambient indie"),
            libraryKeywords = listOf("calm", "chill", "relax", "peace", "breeze", "quiet", "ambient", "lofi", "lo-fi", "soft", "warm", "easy", "still", "serene", "breathe", "unwind"),
        ),
        MoodProfile(
            id = "sleep_dreamy",
            label = "Sleep & Dreamy",
            emoji = "🌙",
            valence = 0.05f,
            energy = 0.08f,
            accentHex = 0xFF8B84E8,
            description = "Floating melodies and low-key ambient tracks for late nights and drifting off.",
            defaultPlaylistTitles = listOf("Drift Off", "3AM Dreamscape", "Quiet Night Sky"),
            searchQueries = listOf("sleep ambient dreamy songs", "late night soft lullaby music", "calm instrumental sleep"),
            libraryKeywords = listOf("sleep", "night", "dream", "moon", "lullaby", "midnight", "stars", "ambient", "drift", "quiet", "whisper", "soft", "cloud", "bedtime"),
        ),
        MoodProfile(
            id = "focus_flow",
            label = "Focus & Flow",
            emoji = "🎧",
            valence = 0.15f,
            energy = 0.38f,
            accentHex = 0xFF56B4D3,
            description = "Steady grooves and low-distraction beats built for studying, coding, or deep work.",
            defaultPlaylistTitles = listOf("Deep Focus Flow", "Study Session Beats", "Locked In"),
            searchQueries = listOf("lofi hip hop study beats", "deep focus instrumental music", "ambient concentration playlist"),
            libraryKeywords = listOf("lofi", "lo-fi", "study", "focus", "instrumental", "beats", "piano", "synth", "chillhop", "coding", "ambient", "jazz", "flow", "work"),
        ),
        MoodProfile(
            id = "happy_uplift",
            label = "Happy & Uplifting",
            emoji = "☀️",
            valence = 0.85f,
            energy = 0.68f,
            accentHex = 0xFFF7C948,
            description = "Bright hooks and feel-good energy to match a great day or lift your spirits.",
            defaultPlaylistTitles = listOf("Golden Hour Boost", "Good Vibes Only", "Bright Day Mix"),
            searchQueries = listOf("feel good happy upbeat songs", "sunny uplifting pop indie songs", "positive mood boost music"),
            libraryKeywords = listOf("happy", "sun", "shine", "good", "smile", "joy", "bright", "dance", "summer", "feel", "magic", "gold", "sweet", "fun", "upbeat", "pop"),
        ),
        MoodProfile(
            id = "energetic_pump",
            label = "Energy & Pump Up",
            emoji = "⚡",
            valence = 0.6f,
            energy = 0.92f,
            accentHex = 0xFFFF8243,
            description = "Hard-hitting momentum for workouts, runs, and feeling unstoppable.",
            defaultPlaylistTitles = listOf("Full Momentum", "Power Up Mix", "Adrenaline Rush"),
            searchQueries = listOf("high energy workout hype songs", "running motivation upbeat music", "gym pump up playlist"),
            libraryKeywords = listOf("gym", "workout", "run", "power", "hype", "fast", "fire", "beast", "energy", "jump", "bass", "edm", "trap", "rock", "hard", "pump", "phonk", "strong"),
        ),
        MoodProfile(
            id = "party_celebrate",
            label = "Party & Celebrate",
            emoji = "🎉",
            valence = 0.9f,
            energy = 0.86f,
            accentHex = 0xFFEC6FA6,
            description = "Big choruses and infectious rhythms for good news, nights out, and friends.",
            defaultPlaylistTitles = listOf("Celebration Mode", "Friday Night Glow", "Turn It Up"),
            searchQueries = listOf("party dance celebration hits", "upbeat night out songs", "club dance pop anthems"),
            libraryKeywords = listOf("party", "dance", "club", "night", "friday", "weekend", "celebrate", "remix", "disco", "groove", "pop", "hits", "funk", "vibe"),
        ),
        MoodProfile(
            id = "nostalgic_warm",
            label = "Nostalgic & Warm",
            emoji = "📼",
            valence = -0.1f,
            energy = 0.35f,
            accentHex = 0xFFD99B66,
            description = "Bittersweet throwbacks and timeless melodies that feel like an old photograph.",
            defaultPlaylistTitles = listOf("Old Memories", "Faded Polaroids", "Throwback Comfort"),
            searchQueries = listOf("nostalgic throwback indie songs", "old memories bittersweet songs", "classic nostalgic hits"),
            libraryKeywords = listOf("old", "memory", "memories", "miss", "back", "yesterday", "time", "classic", "retro", "throwback", "90s", "2000s", "2010s", "remember", "home", "youth"),
        ),
        MoodProfile(
            id = "romantic_soft",
            label = "Romantic & Soft",
            emoji = "💗",
            valence = 0.65f,
            energy = 0.38f,
            accentHex = 0xFFF2849E,
            description = "Tender lyrics and velvet melodies for love, crushes, and warm moments.",
            defaultPlaylistTitles = listOf("Soft Sparks", "Late Night Romance", "Warm Hearts"),
            searchQueries = listOf("romantic love songs soft vibes", "sweet acoustic love ballad", "dreamy rnb romance songs"),
            libraryKeywords = listOf("love", "heart", "you", "baby", "kiss", "romance", "crush", "forever", "with you", "hold", "sweet", "tender", "darling", "rnb", "soul"),
        ),
        MoodProfile(
            id = "confident_drive",
            label = "Confident & Drive",
            emoji = "🚗",
            valence = 0.55f,
            energy = 0.72f,
            accentHex = 0xFF4FD1C5,
            description = "Cool, cruising confidence for road trips, night drives, and main-character energy.",
            defaultPlaylistTitles = listOf("Night Drive Mode", "Windows Down", "Main Character Energy"),
            searchQueries = listOf("night drive chill confident songs", "road trip cruising indie pop", "cool synthwave drive music"),
            libraryKeywords = listOf("drive", "road", "car", "highway", "midnight", "city", "lights", "cool", "boss", "neon", "synth", "cruis", "ride", "speed", "confident"),
        ),
        MoodProfile(
            id = "angry_release",
            label = "Release & Catharsis",
            emoji = "🔥",
            valence = -0.7f,
            energy = 0.9f,
            accentHex = 0xFFE55353,
            description = "Loud, raw tracks to burn off frustration, anger, or tension.",
            defaultPlaylistTitles = listOf("Let It Out", "Steam Valve", "Raw Energy"),
            searchQueries = listOf("angry frustration release rock songs", "cathartic intense alt rock", "heavy venting songs"),
            libraryKeywords = listOf("angry", "rage", "rock", "metal", "punk", "scream", "mad", "burn", "hate", "break", "heavy", "loud", "riot", "rebel", "trap", "intense"),
        ),
        MoodProfile(
            id = "rainy_reflective",
            label = "Rainy & Reflective",
            emoji = "🌧️",
            valence = -0.25f,
            energy = 0.28f,
            accentHex = 0xFF7B9EB8,
            description = "Moody indie, cozy acoustic, and atmospheric songs for rain, coffee, and deep thoughts.",
            defaultPlaylistTitles = listOf("Rain on the Window", "Cloudy Thoughts", "Coffee & Gray Skies"),
            searchQueries = listOf("rainy day indie acoustic songs", "moody reflective coffee shop music", "chill rainy night songs"),
            libraryKeywords = listOf("rain", "storm", "cloud", "grey", "gray", "coffee", "tea", "window", "alone", "think", "moody", "indie", "autumn", "october", "fog", "midnight"),
        ),
    )

    private val moodById = moods.associateBy { it.id }

    private val phraseWeights: Map<String, List<Pair<String, Float>>> = mapOf(
        "comfort_healing" to listOf(
            "rough day" to 3.4f, "bad day" to 3.2f, "worst day" to 3.8f, "hard day" to 3.2f,
            "long day" to 2.5f, "exhausting day" to 2.8f, "tiring day" to 2.5f, "tough day" to 3.0f,
            "heartbreak" to 4.0f, "heartbroken" to 4.0f, "broke up" to 4.0f, "breakup" to 3.8f,
            "feel sad" to 3.5f, "feeling sad" to 3.5f, "really sad" to 3.8f, "sad" to 2.8f,
            "cry" to 3.2f, "crying" to 3.4f, "tears" to 2.6f, "lonely" to 3.4f, "alone" to 2.0f,
            "depressed" to 3.8f, "down" to 1.8f, "low" to 1.5f, "hurt" to 2.8f, "empty" to 2.8f,
            "hopeless" to 3.4f, "overwhelmed" to 2.8f, "tired of everything" to 3.6f, "exhausted" to 2.0f,
            "burnt out" to 3.0f, "burned out" to 3.0f, "burnout" to 3.0f, "scared" to 2.2f,
            "comfort" to 3.0f, "heal" to 2.8f, "healing" to 2.8f, "hug" to 2.4f, "grief" to 3.6f,
            "stressed" to 2.2f, "failed" to 2.8f, "disappointed" to 2.8f, "rejected" to 3.2f,
            "boss yelled" to 3.4f, "argued" to 2.5f, "fight with" to 2.5f, "rough week" to 3.2f,
            "heavy" to 2.0f, "not okay" to 3.4f, "not ok" to 3.2f, "feel awful" to 3.4f,
            "heartache" to 3.6f, "sobbing" to 3.6f, "emotional" to 2.0f, "soft sad" to 3.5f,
        ),
        "calm_peaceful" to listOf(
            "calm" to 3.0f, "peaceful" to 3.2f, "relax" to 3.0f, "relaxing" to 3.0f,
            "chill" to 2.6f, "unwind" to 3.0f, "soothing" to 3.2f, "serene" to 3.0f,
            "anxious" to 3.2f, "anxiety" to 3.4f, "panic" to 3.0f, "overthinking" to 2.8f,
            "breathe" to 2.8f, "meditat" to 3.2f, "yoga" to 3.0f, "zen" to 3.2f,
            "slow down" to 2.8f, "de-stress" to 3.4f, "destress" to 3.4f, "calm down" to 3.4f,
            "stressed" to 2.0f, "stress" to 2.0f, "easy going" to 2.4f, "peace" to 2.8f,
            "quiet" to 2.0f, "gentle" to 2.2f, "sunday morning" to 2.8f, "warm tea" to 2.2f,
            "fresh air" to 2.2f, "soft" to 1.6f, "mellow" to 2.6f, "chill vibes" to 3.0f,
        ),
        "sleep_dreamy" to listOf(
            "sleep" to 3.4f, "sleepy" to 3.6f, "fall asleep" to 4.0f, "can't sleep" to 4.0f,
            "cant sleep" to 4.0f, "insomnia" to 4.0f, "bedtime" to 3.8f, "bed" to 1.8f,
            "lullaby" to 3.8f, "dreamy" to 3.2f, "dream" to 2.0f, "3am" to 3.0f, "2am" to 2.4f,
            "goodnight" to 3.2f, "nap" to 3.0f, "drowsy" to 3.2f, "drift off" to 3.6f,
            "late night sleep" to 3.8f, "nighttime" to 2.2f, "midnight sleep" to 3.6f,
            "exhausted" to 1.8f, "so tired" to 2.6f, "ready to rest" to 3.0f,
        ),
        "focus_flow" to listOf(
            "study" to 3.8f, "studying" to 3.8f, "exam" to 3.4f, "exams" to 3.4f,
            "homework" to 3.4f, "assignment" to 3.2f, "focus" to 3.6f, "concentrate" to 3.6f,
            "productive" to 3.2f, "productivity" to 3.2f, "coding" to 3.6f, "code" to 2.2f,
            "programming" to 3.4f, "reading" to 3.2f, "read a book" to 3.4f, "writing" to 2.8f,
            "deep work" to 3.8f, "office" to 1.8f, "working" to 2.2f, "work" to 1.5f,
            "lofi" to 3.4f, "lo-fi" to 3.4f, "instrumental" to 2.8f, "background music" to 3.2f,
            "lock in" to 3.2f, "locked in" to 3.2f, "brainstorm" to 2.8f,
        ),
        "happy_uplift" to listOf(
            "happy" to 3.4f, "great day" to 3.8f, "good day" to 3.2f, "amazing day" to 3.8f,
            "best day" to 3.8f, "awesome day" to 3.6f, "joy" to 3.2f, "joyful" to 3.4f,
            "excited" to 2.8f, "cheerful" to 3.2f, "smiling" to 3.0f, "smile" to 2.4f,
            "good mood" to 3.4f, "great mood" to 3.6f, "good news" to 3.4f, "grateful" to 3.0f,
            "sunny" to 2.4f, "bright" to 2.2f, "uplifting" to 3.4f, "cheer me up" to 3.8f,
            "feel better" to 3.2f, "lift my mood" to 3.6f, "positive" to 2.8f, "blessed" to 2.8f,
            "aced" to 3.4f, "passed my" to 3.4f, "got the job" to 3.8f, "proud of myself" to 3.2f,
            "optimistic" to 3.0f, "wholesome" to 2.6f, "feel good" to 3.4f,
        ),
        "energetic_pump" to listOf(
            "gym" to 4.0f, "workout" to 4.0f, "work out" to 4.0f, "exercise" to 3.4f,
            "running" to 3.6f, "run" to 2.4f, "jog" to 3.0f, "sprint" to 3.4f,
            "cardio" to 3.6f, "lifting" to 3.6f, "pr" to 2.0f, "beast mode" to 4.0f,
            "pumped" to 3.6f, "pump up" to 3.8f, "hype" to 3.4f, "hyped" to 3.6f,
            "energetic" to 3.6f, "energy" to 2.8f, "adrenaline" to 3.8f, "unstoppable" to 3.6f,
            "motivated" to 3.2f, "motivation" to 3.2f, "intense" to 2.6f, "fast" to 2.0f,
            "power" to 2.2f, "boom" to 2.0f, "wake up" to 2.8f, "morning boost" to 3.0f,
        ),
        "party_celebrate" to listOf(
            "party" to 4.0f, "celebrat" to 3.8f, "dancing" to 3.6f, "dance" to 3.2f,
            "club" to 3.4f, "friday night" to 3.6f, "saturday night" to 3.6f, "weekend" to 2.4f,
            "friends" to 2.2f, "hanging out" to 2.6f, "birthday" to 3.6f, "turn up" to 3.8f,
            "groove" to 2.8f, "bangers" to 3.4f, "banger" to 3.2f, "sing along" to 3.0f,
            "lit" to 2.4f, "festival" to 3.2f, "vibe with friends" to 3.6f,
        ),
        "nostalgic_warm" to listOf(
            "nostalg" to 4.0f, "memories" to 3.4f, "memory" to 3.0f, "throwback" to 3.8f,
            "old days" to 3.8f, "good old" to 3.8f, "childhood" to 3.6f, "growing up" to 3.2f,
            "miss them" to 3.2f, "missing someone" to 3.6f, "miss my" to 3.2f, "bittersweet" to 3.6f,
            "retro" to 3.0f, "90s" to 3.0f, "2000s" to 3.0f, "2010s" to 3.0f, "80s" to 3.0f,
            "remembering" to 3.0f, "old songs" to 3.4f, "classic" to 2.2f, "school days" to 3.4f,
            "college days" to 3.4f, "long ago" to 3.2f, "reminisc" to 3.6f,
        ),
        "romantic_soft" to listOf(
            "in love" to 4.0f, "romantic" to 3.8f, "romance" to 3.8f, "crush" to 3.8f,
            "date night" to 3.8f, "date" to 2.2f, "butterflies" to 3.6f, "falling for" to 3.8f,
            "girlfriend" to 3.2f, "boyfriend" to 3.2f, "partner" to 2.6f, "love song" to 4.0f,
            "love songs" to 4.0f, "cute" to 2.0f, "cuddle" to 3.4f, "holding hands" to 3.6f,
            "affection" to 3.0f, "miss my love" to 3.8f, "wedding" to 3.0f, "slow dance" to 3.6f,
            "heart fluttering" to 3.6f, "ador" to 2.6f,
        ),
        "confident_drive" to listOf(
            "confident" to 3.6f, "confidence" to 3.6f, "driving" to 3.8f, "drive" to 3.0f,
            "road trip" to 4.0f, "night drive" to 4.0f, "cruising" to 3.6f, "windows down" to 3.8f,
            "main character" to 4.0f, "boss energy" to 3.8f, "badass" to 3.8f, "savage" to 3.2f,
            "swagger" to 3.2f, "feeling cool" to 3.4f, "glow up" to 3.2f, "highway" to 3.2f,
            "late night drive" to 4.0f, "city lights" to 3.2f, "bike ride" to 3.2f, "riding" to 2.6f,
        ),
        "angry_release" to listOf(
            "angry" to 4.0f, "mad" to 3.2f, "furious" to 4.0f, "pissed" to 3.8f,
            "frustrated" to 3.4f, "frustration" to 3.4f, "annoyed" to 3.0f, "irritated" to 3.0f,
            "rage" to 4.0f, "scream" to 3.4f, "vent" to 3.4f, "betrayed" to 3.6f,
            "fuming" to 3.6f, "hate" to 2.6f, "fed up" to 3.6f, "sick of" to 3.2f,
            "punch" to 2.6f, "let it out" to 3.2f, "unfair" to 2.6f, "yelled" to 2.4f,
            "resent" to 3.0f, "bitter" to 2.8f,
        ),
        "rainy_reflective" to listOf(
            "rain" to 3.8f, "raining" to 4.0f, "rainy" to 4.0f, "monsoon" to 4.0f,
            "thunder" to 3.0f, "cloudy" to 3.2f, "gloomy" to 3.4f, "foggy" to 3.0f,
            "overcast" to 3.0f, "coffee" to 2.8f, "cafe" to 2.6f, "walking alone" to 3.4f,
            "late night walk" to 3.4f, "night walk" to 3.2f, "thoughtful" to 3.0f,
            "reflective" to 3.4f, "introspect" to 3.4f, "moody" to 3.2f, "window" to 1.8f,
            "melanchol" to 3.2f, "deep thoughts" to 3.4f, "cozy" to 2.2f, "autumn" to 2.6f,
        ),
    )

    private val languageKeywords = mapOf(
        "hindi" to "hindi",
        "bollywood" to "bollywood hindi",
        "punjabi" to "punjabi",
        "tamil" to "tamil",
        "telugu" to "telugu",
        "malayalam" to "malayalam",
        "kannada" to "kannada",
        "bengali" to "bengali",
        "marathi" to "marathi",
        "english" to "english",
        "korean" to "kpop korean",
        "kpop" to "kpop",
        "k-pop" to "kpop",
        "japanese" to "jpop japanese",
        "jpop" to "jpop",
        "j-pop" to "jpop",
        "anime" to "anime",
        "spanish" to "spanish latin",
        "french" to "french",
        "arabic" to "arabic",
        "urdu" to "urdu",
    )

    private val genreKeywords = mapOf(
        "lofi" to "lofi",
        "lo-fi" to "lofi",
        "indie" to "indie",
        "acoustic" to "acoustic",
        "jazz" to "jazz",
        "classical" to "classical",
        "piano" to "piano",
        "guitar" to "guitar",
        "rock" to "rock",
        "metal" to "metal",
        "punk" to "punk",
        "pop" to "pop",
        "rap" to "rap",
        "hip hop" to "hip hop",
        "hip-hop" to "hip hop",
        "rnb" to "r&b",
        "r&b" to "r&b",
        "soul" to "soul",
        "edm" to "edm",
        "electronic" to "electronic",
        "house" to "house",
        "synthwave" to "synthwave",
        "phonk" to "phonk",
        "ambient" to "ambient",
        "ghazal" to "ghazal",
        "sufi" to "sufi",
        "instrumental" to "instrumental",
        "ballad" to "ballad",
        "folk" to "folk",
        "blues" to "blues",
        "country" to "country",
        "k-indie" to "korean indie",
    )

    private val negationTokens = setOf("not", "no", "dont", "don't", "without", "never", "stop", "skip", "avoid", "less", "none")

    override suspend fun analyze(
        userMessage: String,
        previousMood: MoodProfile?,
        hasPreviousTracks: Boolean,
        recentConversation: List<AiChatMessage>,
    ): EmotionAnalysis {
        val raw = userMessage.trim()
        val lower = raw.lowercase(Locale.ROOT)

        val action = detectAction(lower)
        val playlistName = extractPlaylistName(raw)
        val requestedCount = extractRequestedCount(lower) ?: if (action == AiAction.CREATE_PLAYLIST) 12 else 10
        val usesPrevious = hasPreviousTracks && detectsPreviousReference(lower, action)
        val energyShift = detectEnergyShift(lower)
        val languages = detectMatches(lower, languageKeywords)
        val genres = detectMatches(lower, genreKeywords)
        val artistHint = extractArtistHint(raw)

        // Score every mood with negation awareness
        val scores = mutableMapOf<String, Float>()
        val negatedMoodIds = mutableSetOf<String>()

        for ((moodId, entries) in phraseWeights) {
            var score = 0f
            for ((phrase, weight) in entries) {
                val idx = indexOfWordOrPhrase(lower, phrase)
                if (idx >= 0) {
                    if (isNegated(lower, idx)) {
                        score -= weight * 1.4f
                        negatedMoodIds += moodId
                    } else {
                        score += weight
                    }
                }
            }
            if (score != 0f) {
                scores[moodId] = score
            }
        }

        // If user says "not sad" or "something more upbeat" with no strong new mood, shift from previous mood
        if (energyShift != 0f && previousMood != null) {
            val targetEnergy = (previousMood.energy + energyShift).coerceIn(0f, 1f)
            val targetValence = (previousMood.valence + energyShift * 0.6f).coerceIn(-1f, 1f)
            for (mood in moods) {
                if (mood.id in negatedMoodIds) continue
                val dist = abs(mood.energy - targetEnergy) + abs(mood.valence - targetValence)
                val shiftBonus = (1.6f - dist).coerceAtLeast(0f) * 2.1f
                if (mood.id != previousMood.id || energyShift == 0f) {
                    scores[mood.id] = (scores[mood.id] ?: 0f) + shiftBonus
                }
            }
        }

        // If the message is just a follow-up action ("play those", "make a playlist called X"), preserve previous mood
        val topCandidates = scores.entries
            .filter { it.value > 0f && it.key !in negatedMoodIds }
            .sortedByDescending { it.value }

        val primaryMood: MoodProfile
        val secondaryMood: MoodProfile?
        val confidence: Float

        if (topCandidates.isNotEmpty()) {
            primaryMood = moodById[topCandidates[0].key] ?: defaultMoodForTimeOfDay()
            secondaryMood = topCandidates.getOrNull(1)
                ?.takeIf { it.value >= topCandidates[0].value * 0.55f }
                ?.let { moodById[it.key] }
            confidence = (topCandidates[0].value / 6.0f).coerceIn(0.45f, 0.98f)
        } else if (previousMood != null && (usesPrevious || lower.contains("more") || lower.contains("another") || lower.contains("similar"))) {
            primaryMood = previousMood
            secondaryMood = null
            confidence = 0.72f
        } else if (genres.isNotEmpty() || languages.isNotEmpty() || artistHint.isNotEmpty()) {
            primaryMood = defaultMoodForTimeOfDay()
            secondaryMood = null
            confidence = 0.65f
        } else {
            // Check gentle sentiment hints if no exact dictionary hit occurred
            primaryMood = inferFallbackMood(lower) ?: defaultMoodForTimeOfDay()
            secondaryMood = null
            confidence = 0.42f
        }

        // Handle "different vibe" / "surprise me"
        val isSurprise = listOf("different vibe", "something different", "surprise me", "switch it up", "change the vibe")
            .any { lower.contains(it) }
        val finalPrimary = if (isSurprise && previousMood != null && primaryMood.id == previousMood.id) {
            moods.filter { it.id != previousMood.id && it.id !in negatedMoodIds }.random()
        } else {
            primaryMood
        }

        val searchQueries = buildSearchQueries(finalPrimary, secondaryMood, languages, genres, artistHint, raw)
        val suggestedTitle = playlistName ?: pickPlaylistTitle(finalPrimary, languages, genres, artistHint)
        val empathyLine = buildEmpathyLine(finalPrimary, secondaryMood, lower, action, suggestedTitle, usesPrevious)
        val reasonLine = buildReasonLine(finalPrimary, secondaryMood, languages, genres, artistHint, negatedMoodIds)

        return EmotionAnalysis(
            primaryMood = finalPrimary,
            secondaryMood = secondaryMood,
            action = action,
            requestedCount = requestedCount.coerceIn(4, 25),
            requestedPlaylistName = playlistName,
            languageHints = languages,
            genreHints = genres,
            artistOrTopicHints = artistHint,
            negatedMoodIds = negatedMoodIds,
            usesPreviousTracks = usesPrevious,
            energyShift = energyShift,
            confidence = confidence,
            searchQueries = searchQueries,
            empathyLine = empathyLine,
            reasonLine = reasonLine,
            suggestedPlaylistTitle = suggestedTitle,
            engineUsed = name,
        )
    }

    private fun detectAction(lower: String): AiAction {
        val wantsPlaylist = listOf(
            "make a playlist", "create a playlist", "build a playlist", "save a playlist",
            "save as a playlist", "save as playlist", "save these as", "save them as",
            "save it as", "new playlist", "playlist for", "playlist called", "playlist named",
            "turn this into a playlist", "turn these into a playlist", "make me a playlist",
            "create playlist", "make playlist", "put together a playlist", "curate a playlist",
        ).any { lower.contains(it) }
        if (wantsPlaylist) return AiAction.CREATE_PLAYLIST

        val wantsQueue = listOf(
            "add to queue", "queue up", "queue them", "queue those", "queue these",
            "play next", "add them next", "line up", "put in queue",
        ).any { lower.contains(it) }
        if (wantsQueue) return AiAction.QUEUE

        val wantsPlay = listOf(
            "play ", "play it", "play them", "play those", "play these", "start playing",
            "put on", "spin ", "hit play", "blast ", "drop some", "just play", "let's play",
        ).any { lower.startsWith(it.trimStart()) || lower.contains(it) }
        if (wantsPlay && !lower.contains("don't play") && !lower.contains("dont play")) {
            return AiAction.PLAY_NOW
        }

        return AiAction.SUGGEST
    }

    private fun detectsPreviousReference(lower: String, action: AiAction): Boolean {
        val refWords = listOf("those", "these", "them", "that list", "same songs", "above", "previous", "save it", "play it", "queue it")
        if (refWords.any { lower.contains(it) }) return true
        if (action == AiAction.CREATE_PLAYLIST && (lower.contains("called") || lower.contains("named")) && lower.split(" ").size <= 7) {
            return true
        }
        return false
    }

    private fun detectEnergyShift(lower: String): Float {
        return when {
            listOf("more upbeat", "more energy", "more energetic", "louder", "faster", "hypier", "happier", "less sad", "cheer me up", "not sad").any { lower.contains(it) } -> 0.45f
            listOf("softer", "calmer", "slower", "quieter", "more chill", "less loud", "less intense", "toned down", "not loud", "chill out").any { lower.contains(it) } -> -0.45f
            listOf("sadder", "deeper", "more emotional", "heavier").any { lower.contains(it) } -> -0.25f
            else -> 0f
        }
    }

    private fun extractPlaylistName(raw: String): String? {
        val quoted = Regex("""["“”']([^"“”']{2,42})["“”']""").find(raw)
        if (quoted != null && raw.lowercase(Locale.ROOT).contains("playlist")) {
            return quoted.groupValues[1].trim()
        }
        val namedMatch = Regex("""(?:called|named|titled)\s+([A-Za-z0-9 &'\-]{2,42})""", RegexOption.IGNORE_CASE).find(raw)
        if (namedMatch != null) {
            val cleaned = namedMatch.groupValues[1]
                .replace(Regex("""\s+(?:with|for|and\s+play|please).*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (cleaned.length >= 2) return cleaned
        }
        return null
    }

    private fun extractRequestedCount(lower: String): Int? {
        val match = Regex("""\b(\d{1,2})\s+(?:songs?|tracks?|tunes?)\b""").find(lower)
        return match?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun extractArtistHint(raw: String): List<String> {
        val match = Regex("""\b(?:by|like)\s+([A-Z][A-Za-z0-9 .&'-]{1,28})""").find(raw)
        val candidate = match?.groupValues?.get(1)?.trim() ?: return emptyList()
        val stopWords = setOf("Myself", "The", "My", "Me", "You", "Something", "Now", "Tonight")
        if (candidate in stopWords) return emptyList()
        return listOf(candidate)
    }

    private fun detectMatches(lower: String, map: Map<String, String>): List<String> {
        val found = LinkedHashSet<String>()
        for ((key, value) in map) {
            val idx = indexOfWordOrPhrase(lower, key)
            if (idx >= 0 && !isNegated(lower, idx)) {
                found += value
            }
        }
        return found.toList()
    }

    private fun indexOfWordOrPhrase(text: String, phrase: String): Int {
        var start = 0
        while (start < text.length) {
            val idx = text.indexOf(phrase, start)
            if (idx < 0) return -1
            val beforeOk = idx == 0 || !text[idx - 1].isLetterOrDigit()
            val end = idx + phrase.length
            val afterOk = end >= text.length || !text[end].isLetterOrDigit() || phrase.length >= 5
            if (beforeOk && afterOk) return idx
            start = idx + 1
        }
        return -1
    }

    private fun isNegated(text: String, matchIndex: Int): Boolean {
        val windowStart = (matchIndex - 22).coerceAtLeast(0)
        val before = text.substring(windowStart, matchIndex)
        val tokens = before.split(Regex("[^a-zA-Z']+")).filter { it.isNotBlank() }.takeLast(3)
        return tokens.any { it in negationTokens }
    }

    private fun inferFallbackMood(lower: String): MoodProfile? {
        return when {
            lower.contains("!") || lower.contains("yay") || lower.contains("woohoo") -> moodById["happy_uplift"]
            lower.contains("sigh") || lower.contains("meh") || lower.contains("ugh") -> moodById["comfort_healing"]
            lower.contains("bored") -> moodById["confident_drive"]
            else -> null
        }
    }

    fun defaultMoodForTimeOfDay(): MoodProfile {
        val hour = LocalTime.now().hour
        val id = when (hour) {
            in 5..10 -> "happy_uplift"
            in 11..16 -> "focus_flow"
            in 17..20 -> "calm_peaceful"
            in 21..22 -> "rainy_reflective"
            else -> "sleep_dreamy"
        }
        return moodById[id] ?: moods.first()
    }

    private fun buildSearchQueries(
        primary: MoodProfile,
        secondary: MoodProfile?,
        languages: List<String>,
        genres: List<String>,
        artists: List<String>,
        rawMessage: String,
    ): List<String> {
        val prefix = (languages + genres).distinct().take(2).joinToString(" ")
        val queries = LinkedHashSet<String>()

        if (artists.isNotEmpty()) {
            queries += "${artists.first()} ${primary.label.substringBefore(" ").lowercase(Locale.ROOT)} songs"
            queries += "${artists.first()} best songs"
        }

        for (base in primary.searchQueries) {
            queries += if (prefix.isNotBlank()) "$prefix $base" else base
        }

        if (secondary != null) {
            val secBase = secondary.searchQueries.firstOrNull()
            if (secBase != null) {
                queries += if (prefix.isNotBlank()) "$prefix $secBase" else secBase
            }
        }

        // If user typed a short descriptive vibe (no fluff), add it directly for extra specificity
        val cleaned = rawMessage.lowercase(Locale.ROOT)
            .replace(Regex("""\b(make|create|build|me|a|playlist|play|queue|suggest|some|songs?|music|tracks?|called|named|for|i|am|im|i'm|feeling|feel|had|have|my|day|was|very|really|just|want|need|to|listen)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.length in 4..36 && cleaned.count { it.isLetter() } >= 4) {
            queries += "$cleaned songs"
        }

        return queries.toList().take(3)
    }

    private fun pickPlaylistTitle(
        primary: MoodProfile,
        languages: List<String>,
        genres: List<String>,
        artists: List<String>,
    ): String {
        val base = primary.defaultPlaylistTitles.random()
        val tag = when {
            artists.isNotEmpty() -> artists.first()
            languages.isNotEmpty() -> languages.first().replaceFirstChar { it.titlecase(Locale.ROOT) }
            genres.isNotEmpty() -> genres.first().replaceFirstChar { it.titlecase(Locale.ROOT) }
            else -> null
        }
        return if (tag != null && !base.contains(tag, ignoreCase = true)) "$tag · $base" else base
    }

    private fun buildEmpathyLine(
        primary: MoodProfile,
        secondary: MoodProfile?,
        lower: String,
        action: AiAction,
        playlistTitle: String,
        usesPrevious: Boolean,
    ): String {
        if (usesPrevious) {
            return when (action) {
                AiAction.CREATE_PLAYLIST -> "Done — I saved those picks into a new playlist called \"$playlistTitle\"."
                AiAction.PLAY_NOW -> "Starting those tracks for you right now. Enjoy the vibe."
                AiAction.QUEUE -> "Added those songs to your queue so they flow right in."
                AiAction.SUGGEST -> "Here's a fresh look at that vibe."
            }
        }

        val opener = when (primary.id) {
            "comfort_healing" -> if (lower.contains("day")) {
                "Sounds like today really took a lot out of you. Take a breath — here are some gentle, comforting tracks to hold space for you."
            } else {
                "I hear you. When things feel heavy, the right song helps take the edge off — I picked something warm and soothing."
            }
            "calm_peaceful" -> "Let's slow the world down for a bit. I put together calm, easy-breathing songs to help you unwind."
            "sleep_dreamy" -> "Time to let the day fade out. These soft, floating tracks are made for drifting off peacefully."
            "focus_flow" -> "Got you — steady, distraction-free rhythms to help your brain lock in and cruise."
            "happy_uplift" -> "Love that energy! Here are bright, feel-good songs to keep that smile going."
            "energetic_pump" -> "Let's turn it up! High-momentum tracks coming right up to fuel your energy."
            "party_celebrate" -> "Sounds like a moment worth celebrating! I queued up lively, feel-good anthems."
            "nostalgic_warm" -> "There's something special about revisiting old feelings. Here's a warm, nostalgic mix for you."
            "romantic_soft" -> "Soft lights, warm hearts. I picked sweet, tender tracks to match that feeling."
            "confident_drive" -> "Windows down, main-character energy activated. Here's a smooth, confident lineup."
            "angry_release" -> "Valid — sometimes you just need to turn the volume up and let it out. Here's something raw to match."
            "rainy_reflective" -> "Perfect mood for staring out the window. Cozy, thoughtful tracks coming your way."
            else -> "I picked a mix tuned to how you're feeling right now."
        }

        val blend = if (secondary != null) " with a touch of ${secondary.label.lowercase(Locale.ROOT)}" else ""
        val actionSuffix = when (action) {
            AiAction.CREATE_PLAYLIST -> " I'm also saving them as \"$playlistTitle\"."
            AiAction.PLAY_NOW -> " Starting playback right now."
            AiAction.QUEUE -> " Adding them to your queue."
            AiAction.SUGGEST -> ""
        }
        return opener + blend + actionSuffix
    }

    private fun buildReasonLine(
        primary: MoodProfile,
        secondary: MoodProfile?,
        languages: List<String>,
        genres: List<String>,
        artists: List<String>,
        negatedMoodIds: Set<String>,
    ): String {
        val parts = mutableListOf<String>()
        parts += "${primary.emoji} ${primary.label}"
        if (secondary != null) parts += "+ ${secondary.label}"
        if (languages.isNotEmpty()) parts += languages.joinToString(", ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }
        if (genres.isNotEmpty()) parts += genres.joinToString(", ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }
        if (artists.isNotEmpty()) parts += "inspired by ${artists.joinToString(", ")}"
        if (negatedMoodIds.isNotEmpty()) parts += "filtered away from ${negatedMoodIds.size} unwanted vibe(s)"
        return parts.joinToString(" • ")
    }

    fun findMoodById(id: String?): MoodProfile? {
        if (id.isNullOrBlank()) return null
        val norm = id.lowercase(Locale.ROOT).trim().replace('-', '_').replace(' ', '_')
        return moodById[norm] ?: moods.firstOrNull {
            it.label.lowercase(Locale.ROOT).contains(norm) || it.id.contains(norm)
        }
    }
}
