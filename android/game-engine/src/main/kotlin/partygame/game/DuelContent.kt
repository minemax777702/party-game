package partygame.game

internal object DuelContent {
    val lots = listOf(
        "Старинные часы" to 140, "Редкая монета" to 180, "Картина неизвестного художника" to 90,
        "Винтажная гитара" to 200, "Коллекционная марка" to 70, "Серебряная брошь" to 115,
        "Модель паровоза" to 155, "Керамическая ваза" to 80, "Механический фотоаппарат" to 170,
        "Антикварный компас" to 120, "Первое издание книги" to 220, "Хрустальный графин" to 95,
        "Фарфоровая статуэтка" to 130, "Старинная шкатулка" to 160, "Почтовая открытка" to 60,
        "Латунный телескоп" to 190
    )
    val colors = listOf("Красный", "Синий", "Зелёный", "Жёлтый")
    val inks = listOf("#ff8585", "#83b5ff", "#9be38c", "#ffe185")
    // The first eight entries preserve old room checkpoints. New games use long words only.
    val words: List<Pair<String, Set<String>>> get() = GeneratedWordDictionary.words
    val wordDeck: List<Int> get() = words.indices.filter { words[it].first.length >= 10 }
}
