package dev.clomie.octavo

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

class MainThreadTest : ViewModelTest() {
    /** 別のスレッドから応答が届いた後も、[Dispatchers.Main] の処理がテストと同時に進まない */
    @Test
    fun continuesOnThreadOfTest() =
        runTest {
            val response = CompletableDeferred<Unit>()
            val continued = CompletableDeferred<Thread>()
            CoroutineScope(Dispatchers.Main).launch {
                response.await()
                continued.complete(Thread.currentThread())
            }
            testScheduler.runCurrent()

            thread { response.complete(Unit) }

            assertEquals(Thread.currentThread(), continued.await())
        }
}
