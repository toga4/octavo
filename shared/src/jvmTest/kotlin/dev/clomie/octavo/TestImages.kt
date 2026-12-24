package dev.clomie.octavo

import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.test.FakeImageLoaderEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 通信をせずに、[isReadable] に合う URL の画像を、[width] x [height] 画素の 1 色の画像にする。合わない URL は失敗させる */
@OptIn(DelicateCoilApi::class)
fun installImages(
    width: Int = 1080,
    height: Int = 1920,
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    isReadable: (String) -> Boolean,
) {
    val engine =
        FakeImageLoaderEngine
            .Builder()
            .intercept(
                predicate = { it is String && isReadable(it) },
                image = ColorImage(IMAGE_COLOR, width = width, height = height),
            ).build()
    val loader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components { add(engine) }
            .coroutineContext(dispatcher)
            .build()
    SingletonImageLoader.setUnsafe(loader)
}

private const val IMAGE_COLOR = 0xFF5B7FA6.toInt()
