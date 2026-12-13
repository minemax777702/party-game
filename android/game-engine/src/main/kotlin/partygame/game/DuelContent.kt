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
    // Each puzzle uses an offline, curated dictionary of common Russian words.
    private fun puzzle(letters: String, source: String): Pair<String, Set<String>> {
        val counts = letters.lowercase().groupingBy { it }.eachCount()
        val words = source.split(" ").filter { word ->
            word.length >= 3 && word.groupingBy { it }.eachCount().all { (letter, count) -> count <= (counts[letter] ?: 0) }
        }.toSet()
        require(words.size >= 8)
        return letters to words
    }
    val words = listOf(
        puzzle("КАРТОН", "кот ток рот рак рок тон нор акт танк кран кора нота трон крот кант крон картон"),
        puzzle("СТРАНА", "сан наст стан рана раса тара астра страна трос старт ара арна арта"),
        puzzle("МОЛОТОК", "том кот ток лот лом мол толк кол ком мот молот лоток моток колом молоток"),
        puzzle("ПЛАНЕТА", "пан пал лет нет пат тлен план лента лапа плата пенал лапта планета елань ела пена палат"),
        puzzle("КАПИТАН", "пан тик кит тип акт танк кант пика канат капитан тапка нитка пинка капкан"),
        puzzle("КАРЕТА", "рак акт так кат арка кара тара карта карата ракета карета катер терка"),
        puzzle("ПАРУСНИК", "пар суп пас ура спа парус супа парк паук пуск крупа иск рис рак уран рука сура сурик праник парусник"),
        puzzle("КОМПАС", "ком сом сок мак мас сам оса кос пас сап пак скоп коса маска компас")
    )
}
