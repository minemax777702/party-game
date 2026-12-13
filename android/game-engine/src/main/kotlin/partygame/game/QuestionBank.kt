package partygame.game

import kotlin.random.Random

object QuestionBank {
    val categories = linkedMapOf("all" to "Все категории", "geo" to "География", "science" to "Наука", "culture" to "Культура", "math" to "Логика и математика", "general" to "Общие знания")
    private fun facts(category: String, prompt: String, rows: String): List<Question> {
        val entries = rows.trim().lines().map { it.split("|") }
        val answers = entries.map { it[1] }.distinct()
        return entries.mapIndexed { index, row ->
            val correct = row[1]
            val wrong = answers.filterNot { it == correct }.shuffled(Random(index + 41)).take(3)
            Question(prompt.replace("{}", row[0]), listOf(correct) + wrong, 0, category, row[2],
                row.getOrElse(3) { "Правильный ответ: $correct." })
        }
    }

    fun all(): List<Question> {
        val geography = facts("geo", "{} — столица какой страны?", """
Париж|Франции|easy
Рим|Италии|easy
Берлин|Германии|easy
Мадрид|Испании|easy
Лиссабон|Португалии|easy
Токио|Японии|easy
Пекин|Китая|easy
Каир|Египта|easy
Москва|России|easy
Лондон|Великобритании|easy
Оттава|Канады|medium
Канберра|Австралии|medium
Бразилиа|Бразилии|medium
Анкара|Турции|medium
Осло|Норвегии|medium
Хельсинки|Финляндии|medium
Вена|Австрии|medium
Берн|Швейцарии|medium
Сеул|Южной Кореи|medium
Буэнос-Айрес|Аргентины|medium
Веллингтон|Новой Зеландии|medium
Ханой|Вьетнама|medium
Рейкьявик|Исландии|medium
Рабат|Марокко|hard
Маскат|Омана|hard
Тхимпху|Бутана|hard
Габороне|Ботсваны|hard
Кигали|Руанды|hard
Кито|Эквадора|hard
Улан-Батор|Монголии|hard
Бишкек|Кыргызстана|hard
Душанбе|Таджикистана|hard
Таллин|Эстонии|medium
Рига|Латвии|medium
Вильнюс|Литвы|medium
Любляна|Словении|hard
Братислава|Словакии|hard
Скопье|Северной Македонии|hard
Тирана|Албании|hard
Подгорица|Черногории|hard
Сараево|Боснии и Герцеговины|hard
Никосия|Кипра|hard
Дакка|Бангладеш|hard
Шри-Джаяварденепура-Котте|Шри-Ланки|hard
Тбилиси|Грузии|medium
Ереван|Армении|medium
Баку|Азербайджана|medium
Ташкент|Узбекистана|medium
Астана|Казахстана|medium
Варшава|Польши|easy
Прага|Чехии|easy
Афины|Греции|easy
Будапешт|Венгрии|easy
Стокгольм|Швеции|easy
Копенгаген|Дании|easy
Дублин|Ирландии|easy
        """.trimIndent())
        val science = facts("science", "Какой химический символ у элемента «{}»?", """
Водород|H|easy
Кислород|O|easy
Углерод|C|easy
Азот|N|easy
Золото|Au|easy
Серебро|Ag|easy
Железо|Fe|easy
Медь|Cu|easy
Гелий|He|easy
Кальций|Ca|easy
Натрий|Na|medium
Калий|K|medium
Магний|Mg|medium
Алюминий|Al|medium
Кремний|Si|medium
Фосфор|P|medium
Сера|S|medium
Хлор|Cl|medium
Аргон|Ar|medium
Цинк|Zn|medium
Бром|Br|medium
Йод|I|medium
Олово|Sn|medium
Свинец|Pb|medium
Ртуть|Hg|medium
Вольфрам|W|hard
Молибден|Mo|hard
Сурьма|Sb|hard
Висмут|Bi|hard
Кадмий|Cd|hard
Титан|Ti|hard
Кобальт|Co|hard
Никель|Ni|hard
Марганец|Mn|hard
Хром|Cr|hard
Селен|Se|hard
Теллур|Te|hard
Рубидий|Rb|hard
Цезий|Cs|hard
Стронций|Sr|hard
Барий|Ba|hard
Иридий|Ir|hard
Осмий|Os|hard
Палладий|Pd|hard
Родий|Rh|hard
Платина|Pt|medium
Уран|U|medium
Неон|Ne|easy
Литий|Li|easy
Бор|B|medium
Фтор|F|easy
Криптон|Kr|medium
Ксенон|Xe|medium
Радон|Rn|hard
Цирконий|Zr|hard
Гафний|Hf|hard
        """.trimIndent())
        val culture = facts("culture", "Кто написал произведение «{}»?", """
Евгений Онегин|Александр Пушкин|easy
Война и мир|Лев Толстой|easy
Преступление и наказание|Фёдор Достоевский|easy
Мастер и Маргарита|Михаил Булгаков|easy
Мёртвые души|Николай Гоголь|easy
Герой нашего времени|Михаил Лермонтов|easy
Отцы и дети|Иван Тургенев|easy
Чайка|Антон Чехов|easy
Ромео и Джульетта|Уильям Шекспир|easy
Маленький принц|Антуан де Сент-Экзюпери|easy
Робинзон Крузо|Даниэль Дефо|easy
Приключения Тома Сойера|Марк Твен|easy
Дон Кихот|Мигель де Сервантес|medium
Путешествия Гулливера|Джонатан Свифт|medium
Остров сокровищ|Роберт Льюис Стивенсон|medium
Двадцать тысяч лье под водой|Жюль Верн|medium
Гордость и предубеждение|Джейн Остин|medium
Джейн Эйр|Шарлотта Бронте|medium
Портрет Дориана Грея|Оскар Уайльд|medium
Собор Парижской Богоматери|Виктор Гюго|medium
Граф Монте-Кристо|Александр Дюма|medium
1984|Джордж Оруэлл|medium
Старик и море|Эрнест Хемингуэй|medium
Над пропастью во ржи|Джером Сэлинджер|medium
Сто лет одиночества|Габриэль Гарсиа Маркес|hard
Имя розы|Умберто Эко|hard
Замок|Франц Кафка|hard
Чума|Альбер Камю|hard
Степной волк|Герман Гессе|hard
Фауст|Иоганн Вольфганг Гёте|hard
Божественная комедия|Данте Алигьери|hard
Госпожа Бовари|Гюстав Флобер|hard
Красное и чёрное|Стендаль|hard
Отец Горио|Оноре де Бальзак|hard
Моби Дик|Герман Мелвилл|hard
Улисс|Джеймс Джойс|hard
Волшебная гора|Томас Манн|hard
Пикник на обочине|Аркадий и Борис Стругацкие|hard
Обломов|Иван Гончаров|medium
На дне|Максим Горький|medium
Тихий Дон|Михаил Шолохов|medium
Гранатовый браслет|Александр Куприн|medium
Капитанская дочка|Александр Пушкин|easy
Вишнёвый сад|Антон Чехов|easy
Анна Каренина|Лев Толстой|easy
Ревизор|Николай Гоголь|easy
        """.trimIndent())
        val general = facts("general", "Какой вид спорта связан с понятием «{}»?", """
Офсайд и пенальти|Футбол|easy
Трёхочковый бросок|Баскетбол|easy
Шайба|Хоккей|easy
Ракетка и волан|Бадминтон|easy
Тай-брейк и эйс|Теннис|easy
Мат и пат|Шахматы|easy
Кольца и брусья|Спортивная гимнастика|medium
Эстафета 4×100|Лёгкая атлетика|medium
Кроль и баттерфляй|Плавание|medium
Тачдаун|Американский футбол|medium
Скрам|Регби|hard
Камень и щётка|Кёрлинг|medium
Клюшка и лунка|Гольф|easy
Шпага|Фехтование|easy
Иппон|Дзюдо|hard
Снукерный фрейм|Снукер|hard
Страйк и спэр|Боулинг|medium
Тур де Франс|Велоспорт|easy
Трамплин K120|Прыжки на лыжах с трамплина|hard
Форштевень и шверт|Парусный спорт|hard
        """.trimIndent())
        val math = buildList {
            for (a in 2..12) for (b in a..12) {
                val n = a * b
                add(Question("Сколько будет $a × $b?", listOf(n, n+a, n-b, n+1).distinct().map(Int::toString), 0, "math", "easy", "$a × $b = $n."))
            }
            for (a in 12..41) for (b in listOf(3, 7, 9)) {
                val n = a * b
                add(Question("Чему равно $n ÷ $b?", listOf(a, a+1, a-1, a+3).map(Int::toString), 0, "math", "medium", "$a × $b = $n."))
            }
            for (base in 80..390 step 10) for (percent in listOf(15, 25, 40, 60)) {
                val n = base * percent / 100.0
                fun format(value: Double) = if (value % 1 == 0.0) value.toInt().toString() else value.toString().replace('.', ',')
                add(Question("Сколько составляют $percent% от $base?", listOf(n,n+5,n-3,n+10).map(::format), 0, "math", "hard", "$base × $percent ÷ 100 = ${format(n)}."))
            }
            for (a in 3..22) for (step in listOf(3, 5, 7)) {
                val n = a+4*step
                add(Question("Продолжите ряд: $a, ${a+step}, ${a+2*step}, ${a+3*step}, …", listOf(n,n+1,n-1,n+step).map(Int::toString), 0, "math", "medium", "Каждое число увеличивается на $step."))
            }
        }
        return (geography + science + culture + general + math).distinctBy { it.text }
    }
}
