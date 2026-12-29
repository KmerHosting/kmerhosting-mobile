package com.kmerhosting.shared.hosting

import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.Repeat
import com.kmerhosting.shared.net.body
import kotlinx.serialization.json.JsonObject

/** Hosting and email share one door. It may wait half a minute for the product behind it, so the phone waits a little longer. */
internal suspend fun Backend.product(product: String, path: String, payload: JsonObject, repeat: Repeat = Repeat.Never): JsonObject = call(
    "dashboard-product-gateway", "",
    body("product" to product, "service" to "api", "path" to path, "method" to "POST", "payload" to payload),
    repeat, timeoutMillis = 40_000,
)
