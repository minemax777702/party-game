package partygame.game

internal object DuelContent {
    // The first eight entries preserve old room checkpoints. New games use long words only.
    val words: List<Pair<String, Set<String>>> get() = GeneratedWordDictionary.words
    val wordDeck: List<Int> get() = words.indices.filter { words[it].first.length >= 10 }
}
