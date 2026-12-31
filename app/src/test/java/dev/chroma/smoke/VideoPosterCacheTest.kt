package dev.chroma.smoke

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VideoPosterCacheTest {
    @Test fun leavingAPageWhileItsPosterDecodesDoesNotDecodeItAgain() = runBlocking {
        val clip=VideoClip("file:///qa.mp4",8000,1.5f,true)
        val key=PosterKey(clip.source,clip.startMs,clip.aspect)
        val entered=CountDownLatch(1)
        val finish=CountDownLatch(1)
        val loads=AtomicInteger()
        val cache=VideoPosterCache {
            loads.incrementAndGet()
            entered.countDown()
            check(finish.await(5,TimeUnit.SECONDS))
            null
        }
        try {
            withTimeout(10_000) {
                val previous=async { cache.load(key,clip) }
                assertTrue(withContext(Dispatchers.IO) { entered.await(5,TimeUnit.SECONDS) })
                previous.cancel()
                val next=async { cache.load(key,clip) }
                finish.countDown()
                assertSame(next.await(),cache[key])
                assertEquals(1,loads.get())
            }
        } finally {
            finish.countDown()
        }
    }
}
