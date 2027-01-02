package tw.animalkeys.ime.animal

import android.graphics.Canvas

enum class Mood { IDLE, BUSY, DELETE, CHEER, SECRET, SLEEP }

/** 動物所在的位置：[cx] 是中心，[edge] 是鍵盤上緣（掛著的那條線），[u] 是 1dp。 */
class Spot(var cx: Float = 0f, var edge: Float = 0f, var u: Float = 1f)

/**
 * 每種動物共用的介面。新增動物只要實作這個，不會動到打字功能。
 * 時間一律以毫秒計，由外部傳入，方便測試時產生固定畫面。
 */
interface Animal {
    val spot: Spot
    var mood: Mood
    /** 按下按鍵。[onHit] 在手（舌頭、觸手……）真正碰到按鍵時呼叫，用來放特效。 */
    fun reach(x: Float, y: Float, now: Long, onHit: (Float, Float) -> Unit)
    /** 瞄一眼，不伸手 */
    fun glance(x: Float, now: Long)
    fun release(now: Long)
    fun step(now: Long, dt: Float)
    /** 是否還有動作沒做完，需要維持高速重畫。 */
    fun moving(now: Long): Boolean
    fun draw(c: Canvas, now: Long)
    /** 畫一個掉落物（貓是腳印），中心在原點。 */
    fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int)
}
