package com.example.data.remote

import com.example.core.util.ShamsiDateUtils
import com.example.data.local.LocalAccountStorage
import com.example.data.local.StoredUserWorkspace
import com.example.domain.model.CatalogItem
import com.example.domain.model.CatalogItemType
import com.example.domain.model.Customer
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignaturePoint
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionState
import com.example.domain.repository.AdminAccountSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class CloudCallResult<out T> {
    data class Success<T>(val value: T) : CloudCallResult<T>()
    data class ServerError(val httpCode: Int, val code: String, val message: String) : CloudCallResult<Nothing>()
    data class NetworkFailure(val message: String) : CloudCallResult<Nothing>()
}

data class CloudAuthPayload(
    val token: String,
    val workspace: StoredUserWorkspace
)

data class CloudCheckoutSession(
    val orderId: String,
    val plan: SubscriptionPlan,
    val amountUsd: String,
    val checkoutUrl: String
)

data class CloudOrderCheckResult(
    val isPaid: Boolean,
    val plan: SubscriptionPlan,
    val workspace: StoredUserWorkspace?
)

/**
 * کلاینت همگام‌سازی حساب‌ها، پروفایل فروشگاه و اسناد بین وب‌سایت (quotepro.ir) و اپلیکیشن اندروید.
 */
class CloudAccountService(
    private val baseUrls: List<String> = listOf("https://quotepro.ir", "https://quotepro.pages.dev")
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun register(
        fullName: String,
        storeName: String,
        guildName: String,
        phoneOrEmail: String,
        password: String,
        localPasswordHash: String,
        storage: LocalAccountStorage?
    ): CloudCallResult<CloudAuthPayload> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "register")
            put("fullName", fullName)
            put("storeName", storeName)
            put("guildName", guildName)
            put("phoneOrEmail", phoneOrEmail)
            put("password", password)
        }
        executeAuthPost(payload, null) { root ->
            val token = root.optString("token")
            val wsObj = root.optJSONObject("workspace")
                ?: throw IllegalStateException("پاسخ سرور فاقد اطلاعات پروفایل است.")
            CloudAuthPayload(
                token = token,
                workspace = decodeCloudWorkspace(wsObj, localPasswordHash, token, storage)
            )
        }
    }

    suspend fun login(
        phoneOrEmail: String,
        password: String,
        localPasswordHash: String,
        storage: LocalAccountStorage?
    ): CloudCallResult<CloudAuthPayload> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "login")
            put("phoneOrEmail", phoneOrEmail)
            put("password", password)
        }
        executeAuthPost(payload, null) { root ->
            val token = root.optString("token")
            val wsObj = root.optJSONObject("workspace")
                ?: throw IllegalStateException("پاسخ سرور فاقد اطلاعات پروفایل است.")
            CloudAuthPayload(
                token = token,
                workspace = decodeCloudWorkspace(wsObj, localPasswordHash, token, storage)
            )
        }
    }

    suspend fun syncGet(
        token: String,
        localPasswordHash: String,
        storage: LocalAccountStorage?
    ): CloudCallResult<StoredUserWorkspace> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "sync_get")
        }
        executeAuthPost(payload, token) { root ->
            val wsObj = root.optJSONObject("workspace")
                ?: throw IllegalStateException("پاسخ سرور فاقد اطلاعات فضای کاری است.")
            decodeCloudWorkspace(wsObj, localPasswordHash, token, storage)
        }
    }

    suspend fun syncSave(
        token: String,
        workspace: StoredUserWorkspace,
        storage: LocalAccountStorage?
    ): CloudCallResult<StoredUserWorkspace> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "sync_save")
            put("workspace", encodeCloudWorkspace(workspace, storage))
        }
        executeAuthPost(payload, token) { root ->
            val wsObj = root.optJSONObject("workspace")
                ?: throw IllegalStateException("پاسخ سرور فاقد اطلاعات فضای کاری است.")
            decodeCloudWorkspace(wsObj, workspace.passwordHash, token, storage)
        }
    }

    suspend fun adminListAccounts(token: String): CloudCallResult<List<AdminAccountSummary>> =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply { put("action", "admin_list") }
            executeAuthPost(payload, token) { root ->
                val arr = root.optJSONArray("accounts") ?: JSONArray()
                List(arr.length()) { idx ->
                    val ws = decodeCloudWorkspace(arr.getJSONObject(idx), "", null, null)
                    AdminAccountSummary(
                        userId = ws.userId,
                        fullName = ws.fullName,
                        phoneOrEmail = ws.phoneOrEmail,
                        storeName = ws.storeProfile.storeName,
                        guildName = ws.storeProfile.guildName,
                        documentsCount = ws.documents.size,
                        customersCount = ws.customers.size,
                        subscriptionState = ws.subscriptionState,
                        isAdmin = ws.isAdmin,
                        createdAtShamsi = ws.createdAtShamsi,
                        lastLoginAtShamsi = ws.lastLoginAtShamsi,
                        lastLoginAtMillis = ws.lastLoginAtMillis
                    )
                }
            }
        }

    suspend fun adminUpdatePlan(
        token: String,
        targetUserId: String,
        plan: SubscriptionPlan
    ): CloudCallResult<Unit> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "admin_update_plan")
            put("targetUserId", targetUserId)
            put("plan", plan.name)
        }
        executeAuthPost(payload, token) { Unit }
    }

    suspend fun adminResetQuota(
        token: String,
        targetUserId: String
    ): CloudCallResult<Unit> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "admin_reset_quota")
            put("targetUserId", targetUserId)
        }
        executeAuthPost(payload, token) { Unit }
    }

    suspend fun createPaymentCheckout(
        token: String,
        plan: SubscriptionPlan
    ): CloudCallResult<CloudCheckoutSession> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "create_checkout")
            put("plan", plan.name)
        }
        executeEndpointPost("/api/payment", payload, token) { root ->
            val resolvedPlan = runCatching {
                SubscriptionPlan.valueOf(root.optString("plan", plan.name))
            }.getOrDefault(plan)
            CloudCheckoutSession(
                orderId = root.optString("orderId"),
                plan = resolvedPlan,
                amountUsd = root.optString("amountUsd", if (resolvedPlan == SubscriptionPlan.YEARLY) "5.00" else "0.67"),
                checkoutUrl = root.optString("checkoutUrl")
            )
        }
    }

    suspend fun checkPaymentOrder(
        token: String,
        orderId: String,
        localPasswordHash: String,
        storage: LocalAccountStorage?
    ): CloudCallResult<CloudOrderCheckResult> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("action", "check_order")
            if (orderId.isNotBlank()) put("orderId", orderId)
        }
        executeEndpointPost("/api/payment", payload, token) { root ->
            val status = root.optString("status", "PENDING")
            val resolvedPlan = runCatching {
                SubscriptionPlan.valueOf(root.optString("plan"))
            }.getOrDefault(SubscriptionPlan.FREE)
            val wsObj = root.optJSONObject("workspace")
            val ws = wsObj?.let { decodeCloudWorkspace(it, localPasswordHash, token, storage) }
            CloudOrderCheckResult(
                isPaid = status.equals("PAID", ignoreCase = true),
                plan = resolvedPlan,
                workspace = ws
            )
        }
    }

    private fun <T> executeAuthPost(
        bodyObj: JSONObject,
        bearerToken: String?,
        parser: (JSONObject) -> T
    ): CloudCallResult<T> = executeEndpointPost("/api/auth", bodyObj, bearerToken, parser)

    private fun <T> executeEndpointPost(
        path: String,
        bodyObj: JSONObject,
        bearerToken: String?,
        parser: (JSONObject) -> T
    ): CloudCallResult<T> {
        var lastNetworkError = "امکان ارتباط با سرور برقرار نشد."
        for (base in baseUrls) {
            try {
                val builder = Request.Builder()
                    .url("${base.trimEnd('/')}$path")
                    .addHeader("Content-Type", "application/json")
                    .post(bodyObj.toString().toRequestBody(jsonMediaType))
                if (!bearerToken.isNullOrBlank()) {
                    builder.addHeader("Authorization", "Bearer $bearerToken")
                }

                client.newCall(builder.build()).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    val root = runCatching { JSONObject(text) }.getOrNull()
                    if (response.isSuccessful && root != null && root.optBoolean("ok", true)) {
                        return CloudCallResult.Success(parser(root))
                    }
                    val errCode = root?.optString("code").orEmpty()
                    val errMsg = root?.optString("error").orEmpty().ifBlank {
                        "خطای سرور (کد ${response.code})."
                    }
                    return CloudCallResult.ServerError(response.code, errCode, errMsg)
                }
            } catch (io: IOException) {
                lastNetworkError = "عدم دسترسی به اینترنت یا سرور: ${io.localizedMessage ?: "خطای شبکه"}"
            } catch (e: Exception) {
                return CloudCallResult.NetworkFailure(
                    "خطا در پردازش پاسخ سرور: ${e.localizedMessage ?: "نامشخص"}"
                )
            }
        }
        return CloudCallResult.NetworkFailure(lastNetworkError)
    }

    private fun decodeCloudWorkspace(
        obj: JSONObject,
        localPasswordHash: String,
        authToken: String?,
        storage: LocalAccountStorage?
    ): StoredUserWorkspace {
        val userId = obj.optString("userId")
        val phoneOrEmail = obj.optString("phoneOrEmail")
        val normalizedKey = obj.optString("identity").ifBlank {
            ShamsiDateUtils.toEnglishDigits(phoneOrEmail).trim().lowercase()
        }
        val sessionObj = obj.optJSONObject("session") ?: JSONObject()
        val storeObj = obj.optJSONObject("store") ?: obj.optJSONObject("storeProfile") ?: JSONObject()
        val fullName = sessionObj.optString("fullName")
            .ifBlank { storeObj.optString("ownerName") }
            .ifBlank { obj.optString("fullName") }
        val isAdmin = sessionObj.optBoolean("isAdmin", obj.optBoolean("isAdmin", false))

        val todayNumeric = ShamsiDateUtils.today().toNumericString()
        val nowMs = System.currentTimeMillis()
        val createdAtMillis = obj.optLong("createdAtMillis", nowMs)
        val createdAtShamsi = ShamsiDateUtils.toEnglishDigits(
            obj.optString("createdAtShamsi", todayNumeric)
        ).ifBlank { todayNumeric }
        val lastLoginAtMillis = obj.optLong("lastLoginAtMillis", createdAtMillis)
        val lastLoginAtShamsi = ShamsiDateUtils.toEnglishDigits(
            obj.optString("lastLoginAtShamsi", createdAtShamsi)
        ).ifBlank { createdAtShamsi }

        val logoDataUrl = storeObj.optString("logoDataUrl").takeIf { it.isNotBlank() && it != "null" }
        val stampDataUrl = storeObj.optString("stampDataUrl").takeIf { it.isNotBlank() && it != "null" }
        val sellerSigDataUrl = storeObj.optString("sellerSignatureDataUrl").takeIf { it.isNotBlank() && it != "null" }

        val logoUri = storage?.materializeDataUrlToAssetFile(logoDataUrl, "logo_$userId")
            ?: storeObj.optString("logoUri").takeIf { it.isNotBlank() && it != "null" }
        val stampUri = storage?.materializeDataUrlToAssetFile(stampDataUrl, "stamp_$userId")
            ?: storeObj.optString("stampUri").takeIf { it.isNotBlank() && it != "null" }
        val sellerSigUri = storage?.materializeDataUrlToAssetFile(sellerSigDataUrl, "sig_$userId")
            ?: storeObj.optString("sellerSignatureUri").takeIf { it.isNotBlank() && it != "null" }

        val storeProfile = StoreProfile(
            storeName = storeObj.optString("storeName"),
            guildName = storeObj.optString("guildName"),
            ownerName = storeObj.optString("ownerName").ifBlank { fullName },
            phone = storeObj.optString("phone"),
            mobile = storeObj.optString("mobile").ifBlank { phoneOrEmail },
            economicCode = storeObj.optString("economicCode"),
            nationalId = storeObj.optString("nationalId"),
            postalCode = storeObj.optString("postalCode"),
            address = storeObj.optString("address"),
            logoUri = logoUri,
            stampUri = stampUri,
            useBuiltInStamp = storeObj.optBoolean("useBuiltInStamp", false),
            sellerSignatureUri = sellerSigUri,
            sellerSignatureStrokes = decodeStrokes(storeObj.optJSONArray("sellerSignatureStrokes")),
            defaultTaxPercent = storeObj.optDouble("defaultTaxPercent", 9.0),
            defaultValidityDays = storeObj.optInt("defaultValidityDays", 7),
            defaultNotes = storeObj.optString("defaultNotes", "")
        )

        val customersArr = obj.optJSONArray("customers") ?: JSONArray()
        val customers = List(customersArr.length()) { idx -> decodeCustomer(customersArr.getJSONObject(idx)) }

        val catalogArr = obj.optJSONArray("catalog") ?: obj.optJSONArray("catalogItems") ?: JSONArray()
        val catalogItems = List(catalogArr.length()) { idx -> decodeCatalogItem(catalogArr.getJSONObject(idx)) }

        val docsArr = obj.optJSONArray("documents") ?: JSONArray()
        val documents = List(docsArr.length()) { idx -> decodeDocument(docsArr.getJSONObject(idx)) }

        val subObj = obj.optJSONObject("subscription") ?: obj.optJSONObject("subscriptionState") ?: JSONObject()
        val planRaw = subObj.optString("plan").ifBlank { subObj.optString("activePlan") }
        val activePlan = runCatching { SubscriptionPlan.valueOf(planRaw) }.getOrDefault(SubscriptionPlan.FREE)
        val finalizedToday = if (subObj.has("finalizedToday")) {
            subObj.optInt("finalizedToday", 0)
        } else {
            subObj.optInt("finalizedTodayCount", 0)
        }
        val lastQuotaDay = ShamsiDateUtils.toEnglishDigits(
            subObj.optString("lastQuotaDay", obj.optString("lastQuotaDay", todayNumeric))
        ).ifBlank { todayNumeric }

        val startedAtMillis = subObj.optLong("planStartedAtMillis", 0L).takeIf { it > 0L }
        val expiresAtMillis = subObj.optLong("planExpiresAtMillis", 0L).takeIf { it > 0L }
        val lastExpiredPlan = subObj.optString("lastExpiredPlan").takeIf { it.isNotBlank() && it != "null" }
            ?.let { runCatching { SubscriptionPlan.valueOf(it) }.getOrNull() }

        val subscriptionState = SubscriptionState(
            activePlan = activePlan,
            dailyFreeLimit = subObj.optInt("dailyFreeLimit", 1),
            finalizedTodayCount = finalizedToday,
            planExpiryShamsi = subObj.optString("planExpiryShamsi").ifBlank {
                when (activePlan) {
                    SubscriptionPlan.FREE -> "نامحدود (رایگان)"
                    SubscriptionPlan.MONTHLY -> "فعال (ماهانه)"
                    SubscriptionPlan.YEARLY -> if (isAdmin) "نامحدود (ادمین)" else "فعال (سالانه)"
                }
            },
            planStartedAtMillis = startedAtMillis,
            planExpiresAtMillis = expiresAtMillis,
            lastExpiredPlan = lastExpiredPlan
        )

        val nextSequence = if (obj.has("nextSeq")) {
            obj.optInt("nextSeq", 1001)
        } else {
            obj.optInt("nextSequence", 1001)
        }.coerceAtLeast(1001)

        return StoredUserWorkspace(
            userId = userId,
            fullName = fullName,
            phoneOrEmail = phoneOrEmail,
            normalizedKey = normalizedKey,
            passwordHash = localPasswordHash,
            storeProfile = storeProfile,
            customers = customers,
            catalogItems = catalogItems,
            documents = documents,
            nextSequence = nextSequence,
            subscriptionState = subscriptionState,
            lastQuotaDay = lastQuotaDay,
            isAdmin = isAdmin,
            createdAtMillis = createdAtMillis,
            createdAtShamsi = createdAtShamsi,
            lastLoginAtMillis = lastLoginAtMillis,
            lastLoginAtShamsi = lastLoginAtShamsi,
            authToken = authToken
        )
    }

    private fun encodeCloudWorkspace(
        ws: StoredUserWorkspace,
        storage: LocalAccountStorage?
    ): JSONObject {
        val storeObj = JSONObject().apply {
            put("storeName", ws.storeProfile.storeName)
            put("guildName", ws.storeProfile.guildName)
            put("ownerName", ws.storeProfile.ownerName)
            put("phone", ws.storeProfile.phone)
            put("mobile", ws.storeProfile.mobile)
            put("economicCode", ws.storeProfile.economicCode)
            put("nationalId", ws.storeProfile.nationalId)
            put("postalCode", ws.storeProfile.postalCode)
            put("address", ws.storeProfile.address)
            put("useBuiltInStamp", ws.storeProfile.useBuiltInStamp)
            put("defaultTaxPercent", ws.storeProfile.defaultTaxPercent)
            put("defaultValidityDays", ws.storeProfile.defaultValidityDays)
            put("defaultNotes", ws.storeProfile.defaultNotes)
            put("sellerSignatureStrokes", encodeStrokes(ws.storeProfile.sellerSignatureStrokes))
            storage?.readLocalImageAsDataUrl(ws.storeProfile.logoUri)?.let { put("logoDataUrl", it) }
            storage?.readLocalImageAsDataUrl(ws.storeProfile.stampUri)?.let { put("stampDataUrl", it) }
            storage?.readLocalImageAsDataUrl(ws.storeProfile.sellerSignatureUri)?.let { put("sellerSignatureDataUrl", it) }
        }

        return JSONObject().apply {
            put("userId", ws.userId)
            put("identity", ws.normalizedKey)
            put("phoneOrEmail", ws.phoneOrEmail)
            put("store", storeObj)
            put("customers", JSONArray().apply { ws.customers.forEach { put(encodeCustomer(it)) } })
            put("catalog", JSONArray().apply { ws.catalogItems.forEach { put(encodeCatalogItem(it)) } })
            put("documents", JSONArray().apply { ws.documents.forEach { put(encodeDocument(it)) } })
            put("nextSeq", ws.nextSequence)
            put("subscription", JSONObject().apply {
                put("plan", ws.subscriptionState.activePlan.name)
                put("dailyFreeLimit", ws.subscriptionState.dailyFreeLimit)
                put("finalizedToday", ws.subscriptionState.finalizedTodayCount)
                put("lastQuotaDay", ShamsiDateUtils.toPersianDigits(ws.lastQuotaDay))
                put("planExpiryShamsi", ws.subscriptionState.planExpiryShamsi)
                ws.subscriptionState.planStartedAtMillis?.let { put("planStartedAtMillis", it) }
                ws.subscriptionState.planExpiresAtMillis?.let { put("planExpiresAtMillis", it) }
                ws.subscriptionState.lastExpiredPlan?.let { put("lastExpiredPlan", it.name) }
            })
        }
    }

    private fun decodeCustomer(o: JSONObject): Customer {
        val today = ShamsiDateUtils.today()
        val createdObj = o.optJSONObject("createdAt")
        val shamsiDate = if (createdObj != null) {
            ShamsiDateUtils.ShamsiDate(
                year = createdObj.optInt("year", today.year),
                month = createdObj.optInt("month", today.month),
                day = createdObj.optInt("day", today.day)
            )
        } else {
            ShamsiDateUtils.ShamsiDate(
                year = o.optInt("createdYear", today.year),
                month = o.optInt("createdMonth", today.month),
                day = o.optInt("createdDay", today.day)
            )
        }
        return Customer(
            id = o.optString("id"),
            fullName = o.optString("fullName"),
            companyName = o.optString("companyName"),
            phone = o.optString("phone"),
            nationalOrEconomicCode = o.optString("nationalOrEconomicCode").ifBlank { o.optString("code") },
            address = o.optString("address"),
            notes = o.optString("notes"),
            createdAtShamsi = shamsiDate
        )
    }

    private fun encodeCustomer(c: Customer) = JSONObject().apply {
        put("id", c.id)
        put("fullName", c.fullName)
        put("companyName", c.companyName)
        put("phone", c.phone)
        put("code", c.nationalOrEconomicCode)
        put("nationalOrEconomicCode", c.nationalOrEconomicCode)
        put("address", c.address)
        put("notes", c.notes)
        put("createdAt", JSONObject().apply {
            put("year", c.createdAtShamsi.year)
            put("month", c.createdAtShamsi.month)
            put("day", c.createdAtShamsi.day)
        })
    }

    private fun decodeCatalogItem(o: JSONObject) = CatalogItem(
        id = o.optString("id"),
        title = o.optString("title"),
        sku = o.optString("sku"),
        unit = o.optString("unit", "عدد").ifBlank { "عدد" },
        unitPrice = o.optLong("unitPrice", 0L),
        type = runCatching { CatalogItemType.valueOf(o.optString("type")) }.getOrDefault(CatalogItemType.PRODUCT),
        description = o.optString("description").ifBlank { o.optString("desc") }
    )

    private fun encodeCatalogItem(it: CatalogItem) = JSONObject().apply {
        put("id", it.id)
        put("title", it.title)
        put("sku", it.sku)
        put("unit", it.unit)
        put("unitPrice", it.unitPrice)
        put("type", it.type.name)
        put("desc", it.description)
        put("description", it.description)
    }

    private fun decodeDocument(o: JSONObject): QuoteDocument {
        val today = ShamsiDateUtils.today()
        val issueObj = o.optJSONObject("issueDate")
        val issueDate = if (issueObj != null) {
            ShamsiDateUtils.ShamsiDate(
                year = issueObj.optInt("year", today.year),
                month = issueObj.optInt("month", today.month),
                day = issueObj.optInt("day", today.day)
            )
        } else {
            ShamsiDateUtils.ShamsiDate(
                year = o.optInt("issueYear", today.year),
                month = o.optInt("issueMonth", today.month),
                day = o.optInt("issueDay", today.day)
            )
        }
        val itemsArr = o.optJSONArray("items") ?: JSONArray()
        val items = List(itemsArr.length()) { idx ->
            val li = itemsArr.getJSONObject(idx)
            DocumentLineItem(
                id = li.optString("id"),
                catalogItemId = li.optString("catalogItemId")
                    .ifBlank { li.optString("catalogId") }
                    .takeIf { it.isNotBlank() && it != "null" },
                title = li.optString("title"),
                unit = li.optString("unit", "عدد").ifBlank { "عدد" },
                quantity = li.optDouble("quantity", 1.0),
                unitPrice = li.optLong("unitPrice", 0L),
                lineDiscount = li.optLong("lineDiscount", 0L)
            )
        }
        return QuoteDocument(
            id = o.optString("id"),
            documentNumber = o.optString("documentNumber"),
            type = runCatching { DocumentType.valueOf(o.optString("type")) }.getOrDefault(DocumentType.PROFORMA),
            status = runCatching { DocumentStatus.valueOf(o.optString("status")) }.getOrDefault(DocumentStatus.DRAFT),
            customer = decodeCustomer(o.optJSONObject("customer") ?: JSONObject()),
            issueDateShamsi = issueDate,
            validityDays = o.optInt("validityDays", 7),
            items = items,
            invoiceDiscount = o.optLong("invoiceDiscount", 0L),
            taxPercent = o.optDouble("taxPercent", 9.0),
            extraFee = o.optLong("extraFee", 0L),
            notes = o.optString("notes", ""),
            templateId = o.optString("templateId", "tpl_formal").ifBlank { "tpl_formal" },
            includeLogo = o.optBoolean("includeLogo", true),
            includeStamp = o.optBoolean("includeStamp", true),
            signatureStrokes = decodeStrokes(o.optJSONArray("signatureStrokes")),
            signerName = o.optString("signerName"),
            signedAtShamsi = o.optString("signedAtShamsi").ifBlank { o.optString("signedAt") },
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
        )
    }

    private fun encodeDocument(d: QuoteDocument) = JSONObject().apply {
        put("id", d.id)
        put("documentNumber", d.documentNumber)
        put("type", d.type.name)
        put("status", d.status.name)
        put("customer", encodeCustomer(d.customer))
        put("issueDate", JSONObject().apply {
            put("year", d.issueDateShamsi.year)
            put("month", d.issueDateShamsi.month)
            put("day", d.issueDateShamsi.day)
        })
        put("validityDays", d.validityDays)
        put("items", JSONArray().apply {
            d.items.forEach { li ->
                put(JSONObject().apply {
                    put("id", li.id)
                    put("catalogId", li.catalogItemId ?: JSONObject.NULL)
                    put("catalogItemId", li.catalogItemId ?: JSONObject.NULL)
                    put("title", li.title)
                    put("unit", li.unit)
                    put("quantity", li.quantity)
                    put("unitPrice", li.unitPrice)
                    put("lineDiscount", li.lineDiscount)
                })
            }
        })
        put("invoiceDiscount", d.invoiceDiscount)
        put("taxPercent", d.taxPercent)
        put("extraFee", d.extraFee)
        put("notes", d.notes)
        put("templateId", d.templateId)
        put("includeLogo", d.includeLogo)
        put("includeStamp", d.includeStamp)
        put("signatureStrokes", encodeStrokes(d.signatureStrokes))
        put("signerName", d.signerName)
        put("signedAt", d.signedAtShamsi)
        put("signedAtShamsi", d.signedAtShamsi)
        put("createdAtMillis", d.createdAtMillis)
    }

    private fun encodeStrokes(strokes: List<SignatureStroke>): JSONArray {
        return JSONArray().apply {
            strokes.forEach { stroke ->
                val pts = JSONArray()
                stroke.points.forEach { pt ->
                    pts.put(JSONObject().apply {
                        put("x", pt.x.toDouble())
                        put("y", pt.y.toDouble())
                    })
                }
                put(pts)
            }
        }
    }

    private fun decodeStrokes(arr: JSONArray?): List<SignatureStroke> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i ->
            val ptsArr = arr.optJSONArray(i) ?: JSONArray()
            val pts = List(ptsArr.length()) { j ->
                val p = ptsArr.getJSONObject(j)
                SignaturePoint(
                    x = p.optDouble("x", 0.0).toFloat(),
                    y = p.optDouble("y", 0.0).toFloat()
                )
            }
            SignatureStroke(pts)
        }
    }
}
