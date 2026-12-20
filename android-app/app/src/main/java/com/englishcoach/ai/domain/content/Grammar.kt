package com.englishcoach.ai.domain.content

import com.englishcoach.ai.domain.model.GrammarRule

/** Shared grammar library reused across categories (blueprint section 7.3). */
object Grammar {

    val all: List<GrammarRule> = listOf(
        // ---------------- Beginner ----------------
        GrammarRule(
            "present-simple", "Present simple",
            "Use the present simple for habits and facts. Add -s or -es to the verb with he, she and it.",
            listOf("I work in an office.", "She works in a bank.", "He watches TV every evening."),
            listOf(
                q("My brother ___ in Chennai.", "live", "lives", "living", answer = 1, why = "With 'my brother' (he), add -s: lives."),
                q("They ___ cricket on Sundays.", "plays", "play", "playing", answer = 1, why = "With 'they', use the base verb: play."),
                q("She ___ coffee every morning.", "drink", "drinks", "drinking", answer = 1, why = "He/she/it takes -s: drinks."),
            ), B, "tense",
        ),
        GrammarRule(
            "be-verb", "Am, is, are",
            "Use 'am' with I, 'is' with he/she/it and singular nouns, and 'are' with you, we, they and plural nouns.",
            listOf("I am a student.", "The office is near the station.", "We are ready."),
            listOf(
                q("I ___ from Kerala.", "is", "am", "are", answer = 1, why = "'I' always takes 'am'."),
                q("The shops ___ closed today.", "is", "am", "are", answer = 2, why = "'Shops' is plural, so use 'are'."),
                q("My manager ___ very kind.", "is", "are", "am", answer = 0, why = "One person (he/she) takes 'is'."),
            ), B, "verb-be",
        ),
        GrammarRule(
            "articles", "A, an and the",
            "Use 'a' before consonant sounds, 'an' before vowel sounds, and 'the' for something specific or already mentioned.",
            listOf("I have an interview today.", "She is a doctor.", "The interview was difficult."),
            listOf(
                q("I want to be ___ engineer.", "a", "an", "the", answer = 1, why = "'Engineer' starts with a vowel sound."),
                q("Can you close ___ door, please?", "a", "an", "the", answer = 2, why = "We both know which door: use 'the'."),
                q("He bought ___ new phone.", "a", "an", "the", answer = 0, why = "'New' starts with a consonant sound."),
            ), B, "article",
        ),
        GrammarRule(
            "past-simple", "Past simple",
            "Use the past simple for finished actions in the past. Regular verbs add -ed; many common verbs are irregular (go → went).",
            listOf("I visited my aunt yesterday.", "We went to Goa last year.", "She didn't call me."),
            listOf(
                q("Yesterday I ___ to the market.", "go", "went", "goes", answer = 1, why = "'Go' is irregular: went."),
                q("They ___ the project last week.", "finish", "finished", "finishing", answer = 1, why = "Regular verb + -ed."),
                q("I ___ see him at the party.", "didn't", "don't", "not", answer = 0, why = "Past negative: didn't + base verb."),
            ), B, "tense",
        ),
        GrammarRule(
            "prepositions-time", "In, on, at (time)",
            "Use 'at' for exact times, 'on' for days and dates, and 'in' for months, years and parts of the day.",
            listOf("The meeting is at 10 a.m.", "My birthday is on Monday.", "I was born in 1998."),
            listOf(
                q("The train leaves ___ 6 o'clock.", "in", "on", "at", answer = 2, why = "Exact time: at."),
                q("We have a test ___ Friday.", "in", "on", "at", answer = 1, why = "Days: on."),
                q("I usually walk ___ the morning.", "in", "on", "at", answer = 0, why = "Parts of the day: in."),
            ), B, "preposition",
        ),
        GrammarRule(
            "questions", "Making questions",
            "Make questions with do/does or by moving the helping verb before the subject: You are ready → Are you ready?",
            listOf("Do you like tea?", "Where does she work?", "Are they coming?"),
            listOf(
                q("___ you speak Hindi?", "Does", "Do", "Are", answer = 1, why = "'You' takes 'do'."),
                q("Where ___ he live?", "do", "does", "is", answer = 1, why = "'He' takes 'does'."),
                q("___ she your sister?", "Is", "Does", "Do", answer = 0, why = "With 'be', move 'is' to the front."),
            ), B, "question",
        ),
        // ---------------- Intermediate ----------------
        GrammarRule(
            "present-perfect", "Present perfect",
            "Use have/has + past participle for experiences and for actions that started in the past and continue now. Use 'for' with a duration and 'since' with a starting point.",
            listOf("I have worked here for two years.", "She has lived in Pune since 2019.", "Have you ever been to Delhi?"),
            listOf(
                q("I ___ here since 2020.", "work", "have worked", "am working", answer = 1, why = "Started in the past and continues: present perfect."),
                q("She has been a nurse ___ five years.", "since", "for", "from", answer = 1, why = "Duration: for."),
                q("___ you ever tried sushi?", "Did", "Have", "Do", answer = 1, why = "Life experience: Have you ever...?"),
            ), I, "tense",
        ),
        GrammarRule(
            "past-continuous", "Past continuous",
            "Use was/were + -ing for an action in progress in the past, often interrupted by a past simple action.",
            listOf("I was cooking when you called.", "They were waiting at the station.", "What were you doing at 8 p.m.?"),
            listOf(
                q("I ___ TV when the power went off.", "watched", "was watching", "am watching", answer = 1, why = "Action in progress, interrupted."),
                q("They ___ playing when it started to rain.", "was", "were", "are", answer = 1, why = "'They' takes 'were'."),
                q("She was sleeping when the phone ___.", "rang", "was ringing", "rings", answer = 0, why = "The interruption uses past simple."),
            ), I, "tense",
        ),
        GrammarRule(
            "comparatives", "Comparatives and superlatives",
            "Short adjectives add -er/-est (fast → faster → fastest). Long adjectives use more/most (expensive → more expensive → the most expensive).",
            listOf("This laptop is faster than mine.", "It's the most expensive hotel in town.", "Today is better than yesterday."),
            listOf(
                q("This road is ___ than the highway.", "narrow", "narrower", "narrowest", answer = 1, why = "Comparing two things: -er + than."),
                q("She is the ___ student in the class.", "more intelligent", "most intelligent", "intelligenter", answer = 1, why = "Long adjective superlative: the most."),
                q("My cooking is ___ than before.", "good", "better", "best", answer = 1, why = "Irregular: good → better."),
            ), I, "adjective",
        ),
        GrammarRule(
            "modals-polite", "Polite requests (could, would, may)",
            "Use could, would and may to make requests and offers sound polite and professional.",
            listOf("Could you send me the file?", "Would you like some tea?", "May I ask a question?"),
            listOf(
                q("___ you help me with this form?", "Can't", "Could", "Must", answer = 1, why = "'Could you...?' is a polite request."),
                q("___ you like to join us for lunch?", "Would", "Will", "Do", answer = 0, why = "Offers: Would you like...?"),
                q("___ I leave early today?", "May", "Would", "Must", answer = 0, why = "Asking permission politely: May I...?"),
            ), I, "modal",
        ),
        GrammarRule(
            "future-forms", "Will vs going to",
            "Use 'going to' for plans already decided and predictions with evidence. Use 'will' for quick decisions, promises and offers.",
            listOf("I'm going to visit my parents this weekend.", "I'll call you back in five minutes.", "Look at the clouds. It's going to rain."),
            listOf(
                q("I've decided. I ___ learn to drive.", "will", "am going to", "go", answer = 1, why = "A decided plan: going to."),
                q("The phone's ringing. I ___ get it!", "will", "am going to", "get", answer = 0, why = "A quick decision: will."),
                q("I promise I ___ be late again.", "won't", "am not going to", "don't", answer = 0, why = "Promises use will/won't."),
            ), I, "tense",
        ),
        GrammarRule(
            "countable", "Countable and uncountable nouns",
            "Countable nouns have plurals (a chair, two chairs). Uncountable nouns don't (information, advice, luggage). Use 'much' with uncountable and 'many' with countable nouns.",
            listOf("How many emails did you get?", "How much information do you need?", "Can I give you some advice?"),
            listOf(
                q("I have too ___ work today.", "many", "much", "a", answer = 1, why = "'Work' is uncountable."),
                q("She gave me some useful ___.", "advices", "advice", "an advice", answer = 1, why = "'Advice' is uncountable."),
                q("How ___ people came?", "much", "many", "lot", answer = 1, why = "'People' is countable."),
            ), I, "noun",
        ),
        // ---------------- Advanced ----------------
        GrammarRule(
            "conditionals", "Second and third conditionals",
            "Second conditional (If + past, would + verb) for imaginary present situations. Third conditional (If + had + past participle, would have + past participle) for imaginary past situations.",
            listOf("If I had more time, I would learn French.", "If I were you, I'd accept the offer.", "If we had left earlier, we would have caught the train."),
            listOf(
                q("If I ___ rich, I would travel the world.", "am", "were", "will be", answer = 1, why = "Second conditional: If I were..."),
                q("If she had studied, she ___ passed.", "would have", "will have", "would", answer = 0, why = "Third conditional: would have + past participle."),
                q("If I ___ you, I'd talk to the manager.", "was being", "were", "am", answer = 1, why = "Advice: If I were you..."),
            ), A, "conditional",
        ),
        GrammarRule(
            "passive", "The passive voice",
            "Use the passive (be + past participle) when the action is more important than who did it, common in formal and business English.",
            listOf("The report was submitted on time.", "Mistakes were made.", "The new office will be opened next month."),
            listOf(
                q("The contract ___ by both parties yesterday.", "signed", "was signed", "has sign", answer = 1, why = "Past passive: was + past participle."),
                q("English ___ all over the world.", "is spoken", "speaks", "is speaking", answer = 0, why = "Present passive: is + past participle."),
                q("The results ___ next week.", "will announce", "will be announced", "are announce", answer = 1, why = "Future passive: will be + past participle."),
            ), A, "passive",
        ),
        GrammarRule(
            "reported-speech", "Reported speech",
            "When reporting what someone said, usually move the tense back one step and change pronouns: 'I am tired' → She said she was tired.",
            listOf("He said he was busy.", "She told me she had finished the task.", "They asked if I could help."),
            listOf(
                q("'I like the plan.' → He said he ___ the plan.", "likes", "liked", "has liked", answer = 1, why = "Present → past."),
                q("'We will call you.' → They said they ___ call me.", "will", "would", "can", answer = 1, why = "Will → would."),
                q("She ___ me that she was leaving.", "said", "told", "spoke", answer = 1, why = "'Tell' needs an object: told me."),
            ), A, "reported",
        ),
        GrammarRule(
            "relative-clauses", "Relative clauses",
            "Use who (people), which (things) and that (people or things) to add information. Non-defining clauses use commas and never 'that'.",
            listOf("The manager who hired me has left.", "Our office, which is in Bengaluru, has 200 staff.", "This is the laptop that I bought."),
            listOf(
                q("The client ___ called yesterday wants a demo.", "which", "who", "whose", answer = 1, why = "People: who."),
                q("My car, ___ is ten years old, still runs well.", "that", "which", "who", answer = 1, why = "Non-defining clause about a thing: which."),
                q("The woman ___ son is my friend is a doctor.", "who", "whose", "which", answer = 1, why = "Possession: whose."),
            ), A, "clause",
        ),
        GrammarRule(
            "hedging", "Hedging and diplomatic language",
            "Soften opinions and disagreements in professional English with phrases such as 'I'm not sure that...', 'It might be better to...', 'I see your point, however...'.",
            listOf("It might be worth reconsidering the deadline.", "I see your point; however, the data suggests otherwise.", "Perhaps we could look at another option."),
            listOf(
                q("Which sentence is most diplomatic?", "Your idea is wrong.", "I'm not sure that idea will work.", "No, that's bad.", answer = 1, why = "Hedging softens disagreement."),
                q("___ we could postpone the meeting.", "Perhaps", "Must", "Never", answer = 0, why = "'Perhaps' softens a suggestion."),
                q("I see your point; ___, the costs are high.", "because", "however", "so", answer = 1, why = "'However' introduces a polite contrast."),
            ), A, "style",
        ),
        GrammarRule(
            "gerund-infinitive", "Gerunds and infinitives",
            "Some verbs take -ing (enjoy, avoid, finish, suggest). Others take to + verb (want, decide, plan, agree). Some change meaning (stop doing vs stop to do).",
            listOf("I enjoy working with people.", "We decided to launch next month.", "He stopped smoking last year."),
            listOf(
                q("She suggested ___ a break.", "to take", "taking", "take", answer = 1, why = "'Suggest' + -ing."),
                q("They agreed ___ the price.", "lowering", "to lower", "lower", answer = 1, why = "'Agree' + to infinitive."),
                q("I avoid ___ late at night.", "eating", "to eat", "eat", answer = 0, why = "'Avoid' + -ing."),
            ), A, "verb-pattern",
        ),
    )

    fun forLevel(level: com.englishcoach.ai.domain.model.Level) = all.filter { it.level == level }
    fun byId(id: String) = all.firstOrNull { it.id == id }
}
