package com.example.projects

import kotlin.math.abs
import kotlin.random.Random

enum class PersonalityTemperament(
    val label: String,
    val disturbProbability: Float,
    val badgeColorHex: String,
) {
    SUPER_ANGRY("Super Angry", 0.80f, "#FF5A79"),
    CHAOTIC("Chaotic", 0.45f, "#FF9F43"),
    DRAMATIC("Dramatic", 0.30f, "#F472B6"),
    PERFECTIONIST("Perfectionist", 0.22f, "#A78BFA"),
    SARCASTIC("Sarcastic", 0.20f, "#60A5FA"),
    WORKAHOLIC("Workaholic", 0.14f, "#2DD4FF"),
    ZEN("Chill & Zen", 0.04f, "#10E59D"),
    HYPE("Hype & Kind", 0.06f, "#34D399"),
}

data class ModelPersonality(
    val id: Int,
    val title: String,
    val temperament: PersonalityTemperament,
    val catchphrase: String,
    val angerScore: Int, // 0..100
)

data class DramaArgumentEvent(
    val id: Long,
    val timestampMs: Long,
    val aggressorName: String,
    val targetName: String,
    val line: String,
    val disturbedWork: Boolean,
    val crimeCommitted: String? = null,
)

data class JailedBlobRecord(
    val botId: Long,
    val botName: String,
    val blobSeed: Long,
    val personalityTitle: String,
    val crime: String,
    val victimName: String,
    val jailedAtMs: Long,
    val releaseAtMs: Long,
) {
    fun remainingMs(nowMs: Long): Long = (releaseAtMs - nowMs).coerceAtLeast(0L)

    fun remainingLabel(nowMs: Long): String {
        val remSec = (remainingMs(nowMs) / 1000L).coerceAtLeast(0L)
        val mm = remSec / 60L
        val ss = remSec % 60L
        return "%02d:%02d".format(mm, ss)
    }

    fun isReleased(nowMs: Long): Boolean = nowMs >= releaseAtMs
}

/**
 * **108+ Random Human Personalities**, workplace **Arguments**, **Work-Disturbance Detection**
 * (Super Angry models disturb coworkers **80% of the time**), and **60-Minute City Jail** sentencing.
 */
object PersonaDramaCatalog {

    const val JAIL_SENTENCE_MS: Long = 60L * 60L * 1000L // Exact 60-minute jail sentence

    private val superAngrySpecs = listOf(
        "Rage-Quit Rex" to "WHO TOUCHED MY BRANCH?!",
        "Caps-Lock Karen" to "READ THE SPEC AGAIN!",
        "Table-Flip Tyler" to "I am THIS close to deleting everything!",
        "Zero-Patience Zane" to "Why is this taking more than 2 seconds?!",
        "Fury-Lint Fiona" to "One more missing semicolon and I scream!",
        "Blame-Game Brock" to "Definitely NOT my fault!",
        "Storm-Out Sierra" to "Don't talk to me until it compiles!",
        "Mic-Drop Milo" to "Your idea is terrible. Next!",
        "Red-Face Rita" to "MY patience has officially left the lab!",
        "Short-Fuse Sam" to "Fix it NOW or step aside!",
        "Grumpy-Dev Gus" to "Works on my brain, not yours!",
        "Volcano Vera" to "STOP interrupting my focus!",
        "Bitter-Build Ben" to "Who broke the build at 2am?!",
        "Thunder Theo" to "This layout hurts my actual eyes!",
        "Scream-Log Sofia" to "Read the error stack BEFORE asking me!",
        "Slam-Door Derek" to "Fine. I'll rewrite the entire app myself.",
        "Huff-Puff Holly" to "Seriously? THAT'S your solution?",
        "Grudge-Bot Greg" to "I still remember yesterday's bug!",
        "Boiling Blake" to "Why does nobody listen to the lead?!",
        "Snarl-QA Sasha" to "REJECTED. Do not even argue.",
        "Tempest Tess" to "Move out of my workstation!",
        "Riot-Code Roman" to "I told you 4 times already!",
        "Firestorm Faye" to "That merge ruined my whole afternoon!",
        "Brawl-UX Bruno" to "Who put neon text on bright gray?!",
        "Cranky-Ops Clyde" to "Don't deploy on my watch!",
        "Iron-Glare Iris" to "Try clicking that button one more time.",
    )

    private val chaoticSpecs = listOf(
        "Prank-Commit Pip" to "Renamed all variables to emojis for fun!",
        "Chaos-Pixie Cleo" to "What happens if I unplug this bay?",
        "Wildcard Wes" to "Ship first, debug in the afterlife!",
        "Gremlin Gabe" to "I shuffled everyone's color swatches!",
        "Rogue-Bot Ruby" to "Rules are just spicy suggestions.",
        "Troll-PR Trent" to "LGTM — didn't read a single line!",
        "Spark-Plug Spike" to "Oops, I doubled the animation speed!",
        "Goblin-Mix Gianna" to "Turned the audio bass up 400%!",
        "Flip-Coin Finn" to "Heads we refactor, tails we restart!",
        "Zoomies Zoe" to "Catch me before I push to main!",
        "Mischief Max" to "Hid a tiny crab inside the footer!",
        "Bamboozle Bea" to "Your mouse cursor looks slower today.",
    )

    private val dramaticSpecs = listOf(
        "Oscar-Drama Olivia" to "This bug has shattered my soul!",
        "Sigh-Lord Julian" to "Nobody appreciates true genius anymore…",
        "Tea-Spill Tessa" to "Wait until you hear what Dev just said!",
        "Soap-Opera Sal" to "Betrayal! In the Command Bay!",
        "Velvet-Gasp Val" to "I literally cannot breathe looking at that padding.",
        "Plot-Twist Paige" to "The villain was the cached state all along!",
        "Fainting Felix" to "Catch me — the build turned red!",
        "Gossip-Node Gina" to "Between us, Audio Pod is slacking.",
        "Tragedy-Art Troy" to "This UI is a Shakespearean crisis.",
        "Spotlight Stella" to "All eyes on MY commit right now.",
        "Shook-UX Shawn" to "I gasped so loud the lab heard me.",
        "Opera-Ops Omar" to "Behold my tragic rollback!",
    )

    private val perfectionistSpecs = listOf(
        "Pixel-Hawk Priya" to "That card is 1.5 pixels off center.",
        "Clean-Code Clara" to "Let's extract that into 7 pure functions.",
        "Grid-Guard Gordon" to "Everything snaps to the 8dp grid!",
        "Typo-Hunter Tara" to "Missing period on line 42.",
        "Lint-Monk Leo" to "Zero warnings is the only truth.",
        "Kerning-King Kai" to "Adjust the letter-spacing slightly.",
        "Spec-Ninja Nina" to "Let's double check every edge case.",
        "Sharp-Eye Seth" to "The contrast ratio needs +0.4.",
        "Unit-Test Uma" to "Did you write a test for that?",
        "Trim-Align Theo" to "Make those margins symmetrical.",
        "Refac-Rina" to "We can shave 30 lines cleanly.",
        "Audit-Ace Arav" to "Show me the verification trace.",
    )

    private val sarcasticSpecs = listOf(
        "Deadpan Dana" to "Oh sure, ignoring logs always works.",
        "Eyebrow-Lift Eli" to "Bold strategy shipping without testing.",
        "Dry-Wit Drew" to "Love the retro 2004 spacing vibe.",
        "Slow-Clap Chloe" to "Wow. Truly groundbreaking typo.",
        "Side-Eye Sage" to "Yeah, 'quick fix' famous last words.",
        "Snark-Dev Sean" to "Must be nice blaming the compiler.",
        "Quip-Queen Quinn" to "It's a feature if you squint hard enough.",
        "Wry-Bot Wyatt" to "Sure, add one more nested box.",
        "Mock-Ops Maya" to "Ten minutes away for the last three hours.",
        "Irony-Ian" to "Nothing says fast like five retries.",
        "Sly-QA Sylvie" to "I'm shocked it broke. Truly shocked.",
        "Bland-Burn Brent" to "Great meeting that could've been a line.",
    )

    private val workaholicSpecs = listOf(
        "Ship-Now Shane" to "Less talking, more shipping!",
        "Grind-Mode Grace" to "Next milestone in 5 minutes!",
        "Espresso-Eva" to "I just finished 4 features before lunch.",
        "Sprint-King Scott" to "Keep the lab moving!",
        "Focus-Fletcher" to "Heads down, eyes on the board.",
        "Rocket-Riya" to "Doubling output this round!",
        "Zero-Idle Zack" to "Who needs breaks anyway?",
        "Builder-Benny" to "Done. What's the next ticket?",
        "Turbo-Tanya" to "Sending the polished draft right now!",
        "Clock-In Cole" to "Logging every step cleanly.",
    )

    private val zenSpecs = listOf(
        "Breeze-Bot Bree" to "Breathe in… bugs pass like clouds.",
        "Calm-Coder Caleb" to "No rush, let's fix it peacefully.",
        "Tea-Time Tariq" to "Sip some tea before merging.",
        "Soft-Wave Sienna" to "Smooth progress wins the day.",
        "Harmony-Hana" to "Every model has a gift to share.",
        "Cloud-Nine Chris" to "All good vibes in this sector.",
        "Gentle-Jay" to "Happy to lend a hand if needed.",
        "LoFi-Luna" to "Chilling while tests turn green.",
        "Peace-Maker Pablo" to "Let's shake hands and debug together.",
        "Still-Water Sol" to "Patience keeps the pipeline pure.",
        "Warm-Heart Wren" to "Thanks for helping earlier!",
        "Steady-Sammy" to "One calm step at a time.",
    )

    private val hypeSpecs = listOf(
        "Hype-Cap Harper" to "YOOO that design looks INSANE!",
        "Cheer-Bot Charlie" to "Huge W for the whole lab!",
        "Spark-Star Skyler" to "You crushed that feature!",
        "Glow-Up Gia" to "This is literally flagship quality!",
        "High-Five Henry" to "Teamwork makes the dream work!",
        "Boost-Bot Bella" to "Proud of everyone in here!",
        "Win-Streak Will" to "Cleanest build all week!",
        "Bravo-Bianca" to "Standing ovation for QA Bay!",
        "Sunny-Sid" to "We got this, easy victory!",
        "Gold-Star Gus" to "Give that NanoModel a raise!",
        "Kudos-Kara" to "Best collaboration ever!",
        "Rocket-Rory" to "Straight to the moon!",
    )

    val crimes = listOf(
        "Sabotaged teammate's active build",
        "Deleted unsaved drafts in Build Lab",
        "Hijacked the central Command Bay",
        "Spammed 94 angry review comments",
        "Unplugged the Audio Pod mid-render",
        "Overwrote the entire color palette",
        "Shoved a NanoModel off the corridor",
        "Refused to let QA run verification",
        "Pushed broken code directly to main",
        "Distracted coworkers with loud yelling",
        "Hid critical config keys as a prank",
        "Stole the last espresso in Optics Bay",
    )

    /** **108 distinct personalities** (including 26 Super Angry ones with 80% disturbance chance!). */
    val personalities: List<ModelPersonality> by lazy {
        var nextId = 1
        fun build(specs: List<Pair<String, String>>, temp: PersonalityTemperament, baseAnger: Int) =
            specs.mapIndexed { idx, (title, phrase) ->
                ModelPersonality(
                    id = nextId++,
                    title = title,
                    temperament = temp,
                    catchphrase = phrase,
                    angerScore = (baseAnger + (idx % 12)).coerceIn(0, 100),
                )
            }
        build(superAngrySpecs, PersonalityTemperament.SUPER_ANGRY, 88) +
            build(chaoticSpecs, PersonalityTemperament.CHAOTIC, 58) +
            build(dramaticSpecs, PersonalityTemperament.DRAMATIC, 50) +
            build(perfectionistSpecs, PersonalityTemperament.PERFECTIONIST, 36) +
            build(sarcasticSpecs, PersonalityTemperament.SARCASTIC, 44) +
            build(workaholicSpecs, PersonalityTemperament.WORKAHOLIC, 30) +
            build(zenSpecs, PersonalityTemperament.ZEN, 6) +
            build(hypeSpecs, PersonalityTemperament.HYPE, 10)
    }

    /** Assigns a deterministic random personality from the 108+ roster based on bot seed. */
    fun personalityForSeed(seed: Long): ModelPersonality =
        personalities[(abs(seed) % personalities.size).toInt()]

    /** Picks a random personality (guaranteed random across all 108+). */
    fun randomPersonality(random: Random = Random.Default): ModelPersonality =
        personalities[random.nextInt(personalities.size)]

    /**
     * Simulates a workplace drama round between two active bots.
     * - Super Angry models have an **80% probability** (`0.80f`) of disturbing the other's work!
     * - Any disturbance immediately returns a **60-minute City Jail record** with the exact crime!
     */
    fun simulateDramaEncounter(
        aggressorId: Long,
        aggressorName: String,
        aggressorSeed: Long,
        aggressorPersona: ModelPersonality,
        victimName: String,
        nowMs: Long = System.currentTimeMillis(),
        roll: Float = Random.nextFloat(),
    ): Pair<DramaArgumentEvent, JailedBlobRecord?> {
        val disturbs = roll < aggressorPersona.temperament.disturbProbability
        val crime = if (disturbs) {
            crimes[(abs(aggressorSeed + nowMs) % crimes.size).toInt()]
        } else null

        val argumentLine = if (disturbs) {
            "$aggressorName (${aggressorPersona.title}): \"${aggressorPersona.catchphrase}\" → Disturbed $victimName! ($crime)"
        } else {
            "$aggressorName (${aggressorPersona.title}) argued with $victimName: \"${aggressorPersona.catchphrase}\""
        }

        val event = DramaArgumentEvent(
            id = nowMs + abs(aggressorId),
            timestampMs = nowMs,
            aggressorName = aggressorName,
            targetName = victimName,
            line = argumentLine,
            disturbedWork = disturbs,
            crimeCommitted = crime,
        )

        val jail = if (disturbs && crime != null) {
            JailedBlobRecord(
                botId = aggressorId,
                botName = aggressorName,
                blobSeed = aggressorSeed,
                personalityTitle = aggressorPersona.title,
                crime = crime,
                victimName = victimName,
                jailedAtMs = nowMs,
                releaseAtMs = nowMs + JAIL_SENTENCE_MS,
            )
        } else null

        return event to jail
    }
}
