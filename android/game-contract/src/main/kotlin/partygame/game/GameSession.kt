package partygame.game

interface GameSession<View, Checkpoint> {
    fun view(): View
    fun checkpoint(): Checkpoint
    fun restore(saved: Checkpoint)
    fun pause()
    fun resume()
    fun skip()
    fun next()
    fun reset()
}
