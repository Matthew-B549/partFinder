package com.partfinder.app.data.remote

import com.partfinder.app.data.local.ApiSettings
import com.partfinder.app.domain.model.Component
import com.partfinder.app.domain.model.Distributor
import com.partfinder.app.domain.model.DistributorOffer
import com.partfinder.app.domain.model.PriceBreak
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

class DirectDigiKeyClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    private val tokenMutex = Mutex()
    private var cachedToken: String? = null
    private var tokenExpiresAtMs: Long = 0L
    private var tokenFingerprint: String = ""

    private fun baseUrl(settings: ApiSettings): String =
        if (settings.digiKeyUseSandbox) "https://sandbox-api.digikey.com" else "https://api.digikey.com"

    suspend fun getAccessToken(settings: ApiSettings, forceRefresh: Boolean = false): String =
        tokenMutex.withLock {
            val fingerprint = "${settings.digiKeyClientId}:${settings.digiKeyClientSecret}:${settings.digiKeyUseSandbox}"
            val now = System.currentTimeMillis()
            if (!forceRefresh && cachedToken != null && tokenFingerprint == fingerprint && now < tokenExpiresAtMs - 60_000L) {
                return@withLock cachedToken!!
            }

            if (!settings.hasDigiKey) {
                throw IllegalStateException("DigiKey Client ID & Secret are not configured.")
            }

            val body = FormBody.Builder()
                .add("client_id", settings.digiKeyClientId)
                .add("client_secret", settings.digiKeyClientSecret)
                .add("grant_type", "client_credentials")
                .build()

            val request = Request.Builder()
                .url("${baseUrl(settings)}/v1/oauth2/token")
                .post(body)
                .build()

            val responseText = withContext(Dispatchers.IO) {
                httpClient.newCall(request).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("DigiKey OAuth2 failed (${resp.code}): ${raw.take(200)}")
                    }
                    raw
                }
            }

            val obj = json.parseToJsonElement(responseText).jsonObject
            val token = obj.str("access_token")
                ?: throw IllegalStateException("DigiKey OAuth2 response missing access_token")
            val expiresIn = obj.int("expires_in") ?: 600

            cachedToken = token
            tokenFingerprint = fingerprint
            tokenExpiresAtMs = now + expiresIn * 1000L
            token
        }

    suspend fun search(query: String, inStockOnly: Boolean, settings: ApiSettings, limit: Int = 20): List<Component> {
        if (!settings.hasDigiKey) return emptyList()
        val token = getAccessToken(settings)

        val payload = buildJsonObject {
            put("Keywords", query)
            put("Limit", limit)
            put("Offset", 0)
            if (inStockOnly) {
                put(
                    "FilterOptionsRequest",
                    buildJsonObject {
                        put("MarketPlaceFilter", "ExcludeMarketPlace")
                    },
                )
            }
        }

        val responseObj = executeJsonRequest(
            Request.Builder()
                .url("${baseUrl(settings)}/products/v4/search/keyword")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .header("Authorization", "Bearer $token")
                .header("X-DIGIKEY-Client-Id", settings.digiKeyClientId)
                .header("X-DIGIKEY-Locale-Site", "US")
                .header("X-DIGIKEY-Locale-Language", "en")
                .header("X-DIGIKEY-Locale-Currency", "USD")
                .build(),
        )

        return responseObj.arr("Products").mapNotNull { normalizeProduct(it.jsonObject) }
    }

    suspend fun getPart(mpn: String, settings: ApiSettings): Component? {
        if (!settings.hasDigiKey) return null
        val token = getAccessToken(settings)
        val encoded = URLEncoder.encode(mpn, "UTF-8")

        val responseObj = executeJsonRequest(
            Request.Builder()
                .url("${baseUrl(settings)}/products/v4/search/$encoded/productdetails")
                .get()
                .header("Authorization", "Bearer $token")
                .header("X-DIGIKEY-Client-Id", settings.digiKeyClientId)
                .header("X-DIGIKEY-Locale-Site", "US")
                .header("X-DIGIKEY-Locale-Language", "en")
                .header("X-DIGIKEY-Locale-Currency", "USD")
                .build(),
        )

        val productObj = responseObj.obj("Product") ?: responseObj
        return normalizeProduct(productObj)
    }

    private suspend fun executeJsonRequest(request: Request): JsonObject = withContext(Dispatchers.IO) {
        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("DigiKey API error (${resp.code}): ${raw.take(200)}")
            }
            json.parseToJsonElement(raw).jsonObject
        }
    }

    private fun normalizeProduct(product: JsonObject): Component? {
        val mpn = product.str("ManufacturerProductNumber").orEmpty().trim()
        if (mpn.isBlank()) return null

        val manufacturer = product.obj("Manufacturer")?.str("Name").orEmpty().ifBlank { "Unknown" }
        val descObj = product.obj("Description")
        val description = descObj?.str("ProductDescription")
            ?.ifBlank { descObj.str("DetailedDescription").orEmpty() }
            .orEmpty()
        val categoryName = product.obj("Category")?.str("Name").orEmpty()

        val attributes = LinkedHashMap<String, String>()
        var rawPackage = ""
        for (elem in product.arr("Parameters")) {
            val param = elem as? JsonObject ?: continue
            val key = param.str("ParameterText").orEmpty()
            val value = param.str("ValueText").orEmpty()
            if (key.isBlank() || value.isBlank()) continue
            attributes[key] = value
            if (rawPackage.isBlank() &&
                (key.contains("package / case", ignoreCase = true) ||
                    key.contains("supplier device package", ignoreCase = true))
            ) {
                rawPackage = value
            }
        }

        val lifecycleRaw = product.obj("ProductStatus")?.str("Status").orEmpty()
        if (lifecycleRaw.isNotBlank()) attributes["Lifecycle"] = lifecycleRaw

        val variations = product.arr("ProductVariations").mapNotNull { it as? JsonObject }
        val preferred = variations.firstOrNull { v ->
            v.obj("PackageType")?.str("Name").orEmpty().contains("cut tape", ignoreCase = true)
        } ?: variations.minByOrNull { it.int("MinimumOrderQuantity") ?: 1 }

        val pricingArray = preferred?.arr("StandardPricing")?.takeIf { it.isNotEmpty() }
            ?: product.arr("StandardPricing")

        val priceBreaks = pricingArray.mapNotNull { tierElem ->
            val tier = tierElem as? JsonObject ?: return@mapNotNull null
            val qty = tier.int("BreakQuantity") ?: 1
            val price = tier.double("UnitPrice") ?: DirectNormalizer.parsePrice(tier.str("UnitPrice"))
                ?: return@mapNotNull null
            PriceBreak(minQuantity = qty, unitPrice = price, currency = "USD")
        }.sortedBy { it.minQuantity }

        val stock = preferred?.int("QuantityAvailableforPackageType")
            ?: product.int("QuantityAvailable")
            ?: 0

        val offer = DistributorOffer(
            distributor = Distributor.DIGIKEY,
            distributorPartNumber = preferred?.str("DigiKeyProductNumber").orEmpty().ifBlank { mpn },
            stockCount = stock.coerceAtLeast(0),
            priceBreaks = priceBreaks,
            productUrl = product.str("ProductUrl").orEmpty(),
            datasheetUrl = product.str("DatasheetUrl")?.takeIf { it.isNotBlank() },
            minimumOrderQuantity = (preferred?.int("MinimumOrderQuantity") ?: 1).coerceAtLeast(1),
        )

        return Component(
            mpn = mpn,
            manufacturer = manufacturer,
            description = description,
            category = DirectNormalizer.inferCategory(categoryName, description),
            packageFootprint = DirectNormalizer.normalizeFootprint(rawPackage.ifBlank { description }),
            lifecycleStatus = DirectNormalizer.normalizeLifecycle(lifecycleRaw),
            imageUrl = product.str("PhotoUrl")?.takeIf { it.isNotBlank() },
            attributes = attributes,
            offers = listOf(offer),
        )
    }
}

class DirectMouserClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    suspend fun search(query: String, inStockOnly: Boolean, settings: ApiSettings, limit: Int = 20): List<Component> {
        if (!settings.hasMouser) return emptyList()

        val payload = buildJsonObject {
            put(
                "SearchByKeywordRequest",
                buildJsonObject {
                    put("keyword", query)
                    put("records", limit)
                    put("startingRecord", 0)
                    put("searchOptions", if (inStockOnly) "InStock" else "None")
                    put("searchWithYourSignUpLanguage", "false")
                },
            )
        }

        val root = post("/search/keyword", payload, settings)
        val parts = root.obj("SearchResults")?.arr("Parts").orEmpty()
        return parts.mapNotNull { (it as? JsonObject)?.let(::normalizePart) }
    }

    suspend fun getPart(mpn: String, settings: ApiSettings): Component? {
        if (!settings.hasMouser) return null

        val payload = buildJsonObject {
            put(
                "SearchByPartRequest",
                buildJsonObject {
                    put("mouserPartNumber", mpn)
                    put("partSearchOptions", "Exact")
                },
            )
        }

        val root = post("/search/partnumber", payload, settings)
        val parts = root.obj("SearchResults")?.arr("Parts")
            ?.mapNotNull { it as? JsonObject }
            .orEmpty()
        val exact = parts.firstOrNull {
            it.str("ManufacturerPartNumber").equals(mpn, ignoreCase = true)
        } ?: parts.firstOrNull()
        return exact?.let(::normalizePart)
    }

    private suspend fun post(path: String, bodyObj: JsonObject, settings: ApiSettings): JsonObject {
        val encodedKey = URLEncoder.encode(settings.mouserApiKey, "UTF-8")
        val request = Request.Builder()
            .url("https://api.mouser.com/api/v1$path?apiKey=$encodedKey")
            .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
            .build()

        return withContext(Dispatchers.IO) {
            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Mouser API error (${resp.code}): ${raw.take(200)}")
                }
                val parsed = json.parseToJsonElement(raw).jsonObject
                val errors = parsed.arr("Errors")
                if (errors.isNotEmpty()) {
                    val firstMsg = (errors.firstOrNull() as? JsonObject)?.str("Message") ?: "Mouser error"
                    throw IllegalStateException("Mouser API: $firstMsg")
                }
                parsed
            }
        }
    }

    private fun normalizePart(part: JsonObject): Component? {
        val mpn = part.str("ManufacturerPartNumber").orEmpty().trim()
        if (mpn.isBlank()) return null

        val manufacturer = part.str("Manufacturer").orEmpty().ifBlank { "Unknown" }
        val description = part.str("Description").orEmpty()
        val categoryName = part.str("Category").orEmpty()

        val attributes = LinkedHashMap<String, String>()
        var rawPackage = ""
        for (elem in part.arr("ProductAttributes")) {
            val attr = elem as? JsonObject ?: continue
            val key = attr.str("AttributeName").orEmpty()
            val value = attr.str("AttributeValue").orEmpty()
            if (key.isBlank() || value.isBlank()) continue
            attributes[key] = value
            if (rawPackage.isBlank() &&
                (key.contains("package / case", ignoreCase = true) ||
                    key.contains("case code", ignoreCase = true))
            ) {
                rawPackage = value
            }
        }

        val lifecycleRaw = part.str("LifecycleStatus").orEmpty()
        if (lifecycleRaw.isNotBlank()) attributes["Lifecycle"] = lifecycleRaw

        val priceBreaks = part.arr("PriceBreaks").mapNotNull { tierElem ->
            val tier = tierElem as? JsonObject ?: return@mapNotNull null
            val qty = tier.int("Quantity") ?: 1
            val price = DirectNormalizer.parsePrice(tier.str("Price")) ?: return@mapNotNull null
            PriceBreak(
                minQuantity = qty,
                unitPrice = price,
                currency = tier.str("Currency").orEmpty().ifBlank { "USD" },
            )
        }.sortedBy { it.minQuantity }

        val stock = DirectNormalizer.parseStock(
            part.str("AvailabilityInStock") ?: part.str("Availability"),
        )
        val moq = DirectNormalizer.parseStock(part.str("Min")).coerceAtLeast(1)

        val offer = DistributorOffer(
            distributor = Distributor.MOUSER,
            distributorPartNumber = part.str("MouserPartNumber").orEmpty().ifBlank { mpn },
            stockCount = stock,
            priceBreaks = priceBreaks,
            productUrl = part.str("ProductDetailUrl").orEmpty(),
            datasheetUrl = part.str("DataSheetUrl")?.takeIf { it.isNotBlank() },
            minimumOrderQuantity = moq,
        )

        return Component(
            mpn = mpn,
            manufacturer = manufacturer,
            description = description,
            category = DirectNormalizer.inferCategory(categoryName, description),
            packageFootprint = DirectNormalizer.normalizeFootprint(rawPackage.ifBlank { description }),
            lifecycleStatus = DirectNormalizer.normalizeLifecycle(lifecycleRaw),
            imageUrl = part.str("ImagePath")?.takeIf { it.isNotBlank() },
            attributes = attributes,
            offers = listOf(offer),
        )
    }
}

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull
        ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

private fun JsonObject.double(key: String): Double? =
    (this[key] as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.obj(key: String): JsonObject? =
    this[key] as? JsonObject

private fun JsonObject.arr(key: String): List<JsonElement> =
    (this[key] as? JsonArray)?.jsonArray ?: emptyList()
