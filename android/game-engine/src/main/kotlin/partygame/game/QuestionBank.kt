package partygame.game

import kotlin.random.Random

object QuestionBank {
    val categories = linkedMapOf(
        "geo" to "География", "history" to "История", "nature" to "Природа",
        "science" to "Наука", "tech" to "Технологии", "culture" to "Культура",
        "cinema" to "Кино и мультфильмы", "sport" to "Спорт",
        "food" to "Еда и быт", "math" to "Логика и математика"
    )

    private val bank by lazy {
        (GeographyQuestions.all() + HistoryQuestions.all() + NatureQuestions.all() +
            ScienceQuestions.all() + TechnologyQuestions.all() + CultureQuestions.all() +
            CinemaQuestions.all() + SportQuestions.all() + FoodQuestions.all() + LogicQuestions.all()).also { list ->
            check(list.size == 1000 && list.distinctBy { it.text }.size == 1000)
            check(list.groupingBy { it.category }.eachCount() == categories.keys.associateWith { 100 })
            check(list.all { it.text.isNotBlank() && it.options.size == 4 && it.options.distinct().size == 4 && it.correct in it.options.indices })
        }
    }

    fun all(): List<Question> = bank
}

/** Each group uses a coherent set of alternatives (countries, authors, etc.). */
internal fun questionGroup(category: String, prompt: String, rows: String): List<Question> {
    val entries = rows.trim().lines().map { it.trim().split("|") }
    require(entries.size == 20 && entries.all { it.size == 2 || it.size == 5 })
    val answers = entries.map { it[1] }.distinct()
    return entries.mapIndexed { index, row ->
        val text = if (prompt.isEmpty()) row[0] else prompt.replace("{}",row[0])
        val correct = row[1]
        val wrong = if (row.size == 5) row.drop(2) else answers.filterNot { it == correct }
            .shuffled(Random(text.hashCode())).take(3)
        val options = listOf(correct) + wrong
        require(options.size == 4 && options.distinct().size == 4)
        val difficulty = when (index) { in 0..7 -> "easy"; in 8..15 -> "medium"; else -> "hard" }
        Question(text, options, 0, category, difficulty, "Правильный ответ: $correct.")
    }
}
