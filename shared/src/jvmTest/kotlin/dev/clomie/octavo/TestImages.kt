package dev.clomie.octavo

import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.test.FakeImageLoaderEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 通信をせずに、[isReadable] に合う URL の画像を、[width] x [height] 画素の [color] の画像にする。合わない URL は失敗させる */
@OptIn(DelicateCoilApi::class)
fun installImages(
    width: Int = 1080,
    height: Int = 1920,
    color: Int = IMAGE_COLOR,
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    isReadable: (String) -> Boolean,
) {
    val engine =
        FakeImageLoaderEngine
            .Builder()
            .intercept(
                predicate = { it is String && isReadable(it) },
                image = ColorImage(color, width = width, height = height),
            ).build()
    val loader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components { add(engine) }
            .coroutineContext(dispatcher)
            .build()
    SingletonImageLoader.setUnsafe(loader)
}

/** 通信をせずに、URL の中にある画像だけを、本物の部品でデコードする */
@OptIn(DelicateCoilApi::class)
fun installEmbeddedImages(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) =
    SingletonImageLoader.setUnsafe(
        ImageLoader.Builder(PlatformContext.INSTANCE).coroutineContext(dispatcher).build(),
    )

/** 画像の読み込みとデコードを本物の部品で行い、通信だけを [respond] に替える */
@OptIn(DelicateCoilApi::class, ExperimentalCoilApi::class)
fun installImageServer(respond: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
    SingletonImageLoader.setUnsafe(
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components { add(KtorNetworkFetcherFactory(HttpClient(MockEngine(respond)))) }
            .diskCache(null)
            .build(),
    )

private const val IMAGE_COLOR = 0xFF5B7FA6.toInt()
