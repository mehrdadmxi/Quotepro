package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.core.util.ShamsiDateUtils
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
import com.example.domain.model.UserSession
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * داده‌های کامل فضای کاری یک کاربر ثبت‌نام‌شده.
 */
data class StoredUserWorkspace(
    val userId: String,
    val fullName: String,
    val phoneOrEmail: String,
    val normalizedKey: String,
    val passwordHash: String,
    val storeProfile: StoreProfile,
    val customers: List<Customer> = emptyList(),
    val catalogItems: List<CatalogItem> = emptyList(),
    val documents: List<QuoteDocument> = emptyList(),
    val nextSequence: Int = 1001,
    val subscriptionState: SubscriptionState = SubscriptionState(),
    val lastQuotaDay: String = ShamsiDateUtils.today().toNumericString(),
    val isAdmin: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val createdAtShamsi: String = ShamsiDateUtils.today().toNumericString(),
    val lastLoginAtMillis: Long = createdAtMillis,
    val lastLoginAtShamsi: String = createdAtShamsi,
    val authToken: String? = null
) {
    fun toUserSession(): UserSession = UserSession(
        userId = userId,
        fullName = fullName,
        phoneOrEmail = phoneOrEmail,
        isLoggedIn = true,
        isAdmin = isAdmin,
        createdAtShamsi = createdAtShamsi,
        lastLoginAtShamsi = lastLoginAtShamsi,
        lastLoginAtMillis = lastLoginAtMillis
    )
}

/**
 * ذخیره‌ساز محلی واقعی حساب‌های کاربری، اطلاعات صنف/فروشگاه، لوگو، مهر، امضا و اسناد در SharedPreferences.
 */
class LocalAccountStorage(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getActiveUserId(): String? = prefs.getString(KEY_ACTIVE_USER_ID, null)

    fun setActiveUserId(userId: String?) {
        prefs.edit().apply {
            if (userId == null) remove(KEY_ACTIVE_USER_ID) else putString(KEY_ACTIVE_USER_ID, userId)
        }.apply()
    }

    fun loadAllWorkspaces(): MutableMap<String, StoredUserWorkspace> {
        val raw = prefs.getString(KEY_WORKSPACES_JSON, null) ?: return mutableMapOf()
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableMapOf<String, StoredUserWorkspace>()
            val todayStr = ShamsiDateUtils.today().toNumericString()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val ws = decodeWorkspace(obj)
                val adjustedWs = if (ws.lastQuotaDay != todayStr) {
                    ws.copy(
                        subscriptionState = ws.subscriptionState.copy(finalizedTodayCount = 0),
                        lastQuotaDay = todayStr
                    )
                } else {
                    ws
                }
                result[adjustedWs.userId] = adjustedWs
            }
            result
        }.getOrElse { mutableMapOf() }
    }

    fun saveAllWorkspaces(workspaces: Map<String, StoredUserWorkspace>) {
        val arr = JSONArray()
        workspaces.values.forEach { arr.put(encodeWorkspace(it)) }
        prefs.edit().putString(KEY_WORKSPACES_JSON, arr.toString()).apply()
    }

    /**
     * کپی امن تصویر انتخاب‌شده (لوگو، مهر یا امضا) در حافظه داخلی اپلیکیشن تا پس از بستن برنامه همچنان معتبر بماند.
     */
    fun copyImageUriToInternalStorage(uriString: String, filePrefix: String): String? {
        if (uriString.startsWith("file://")) return uriString
        return runCatching {
            val uri = Uri.parse(uriString)
            val mime = appContext.contentResolver.getType(uri).orEmpty()
            val ext = if (mime.contains("png", ignoreCase = true)) "png" else "jpg"
            val dir = File(appContext.filesDir, "store_assets").apply { mkdirs() }
            val dest = File(dir, "${filePrefix}_${System.currentTimeMillis()}.$ext")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            Uri.fromFile(dest).toString()
        }.getOrNull()
    }

    fun materializeDataUrlToAssetFile(dataUrl: String?, filePrefix: String): String? {
        if (dataUrl.isNullOrBlank() || !dataUrl.startsWith("data:image", ignoreCase = true)) return null
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx <= 0) return null
        val header = dataUrl.substring(0, commaIdx).lowercase()
        val base64Part = dataUrl.substring(commaIdx + 1)
        val ext = if (header.contains("png")) "png" else "jpg"
        return runCatching {
            val bytes = android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val dir = File(appContext.filesDir, "store_assets").apply { mkdirs() }
            val stableHash = (bytes.contentHashCode() and 0x7FFFFFFF).toString(16)
            val dest = File(dir, "${filePrefix}_$stableHash.$ext")
            if (!dest.exists()) {
                dest.writeBytes(bytes)
            }
            Uri.fromFile(dest).toString()
        }.getOrNull()
    }

    fun readLocalImageAsDataUrl(uriString: String?, maxBytes: Int = 450_000): String? {
        if (uriString.isNullOrBlank()) return null
        if (uriString.startsWith("data:image", ignoreCase = true)) return uriString
        return runCatching {
            val bytes = if (uriString.startsWith("file://")) {
                val path = Uri.parse(uriString).path ?: return null
                val file = File(path)
                if (!file.exists() || file.length() > maxBytes) return null
                file.readBytes()
            } else {
                appContext.contentResolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
                    ?: return null
            }
            if (bytes.isEmpty() || bytes.size > maxBytes) return null
            val mime = if (uriString.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
            val encoded = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            "data:$mime;base64,$encoded"
        }.getOrNull()
    }

    fun deleteWorkspaceAssets(
        removedWorkspace: StoredUserWorkspace,
        remainingWorkspaces: Collection<StoredUserWorkspace>
    ) {
        val referencedUris = remainingWorkspaces.flatMap { ws ->
            listOfNotNull(
                ws.storeProfile.logoUri,
                ws.storeProfile.stampUri,
                ws.storeProfile.sellerSignatureUri
            )
        }.toSet()

        listOfNotNull(
            removedWorkspace.storeProfile.logoUri,
            removedWorkspace.storeProfile.stampUri,
            removedWorkspace.storeProfile.sellerSignatureUri
        ).distinct().forEach { uriStr ->
            if (uriStr.startsWith("file://") && uriStr !in referencedUris) {
                runCatching {
                    val path = Uri.parse(uriStr).path ?: return@runCatching
                    val file = File(path)
                    if (file.exists()) {
                        file.delete()
                    }
                }
            }
        }
    }

    private fun encodeWorkspace(ws: StoredUserWorkspace): JSONObject {
        return JSONObject().apply {
            put("userId", ws.userId)
            put("fullName", ws.fullName)
            put("phoneOrEmail", ws.phoneOrEmail)
            put("normalizedKey", ws.normalizedKey)
            put("passwordHash", ws.passwordHash)
            put("storeProfile", encodeStore(ws.storeProfile))
            put("customers", JSONArray().apply { ws.customers.forEach { put(encodeCustomer(it)) } })
            put("catalogItems", JSONArray().apply { ws.catalogItems.forEach { put(encodeCatalogItem(it)) } })
            put("documents", JSONArray().apply { ws.documents.forEach { put(encodeDocument(it)) } })
            put("nextSequence", ws.nextSequence)
            put("subscriptionState", encodeSubscription(ws.subscriptionState))
            put("lastQuotaDay", ws.lastQuotaDay)
            put("isAdmin", ws.isAdmin)
            put("createdAtMillis", ws.createdAtMillis)
            put("createdAtShamsi", ws.createdAtShamsi)
            put("lastLoginAtMillis", ws.lastLoginAtMillis)
            put("lastLoginAtShamsi", ws.lastLoginAtShamsi)
            put("authToken", ws.authToken ?: JSONObject.NULL)
        }
    }

    private fun decodeWorkspace(obj: JSONObject): StoredUserWorkspace {
        val customersArr = obj.optJSONArray("customers") ?: JSONArray()
        val customers = List(customersArr.length()) { decodeCustomer(customersArr.getJSONObject(it)) }

        val catalogArr = obj.optJSONArray("catalogItems") ?: JSONArray()
        val catalog = List(catalogArr.length()) { decodeCatalogItem(catalogArr.getJSONObject(it)) }

        val docsArr = obj.optJSONArray("documents") ?: JSONArray()
        val docs = List(docsArr.length()) { decodeDocument(docsArr.getJSONObject(it)) }

        val todayStr = ShamsiDateUtils.today().toNumericString()
        val nowMillis = System.currentTimeMillis()
        val createdAtMillis = obj.optLong("createdAtMillis", nowMillis)
        val createdAtShamsi = obj.optString("createdAtShamsi", todayStr).ifBlank { todayStr }
        val lastLoginAtMillis = obj.optLong("lastLoginAtMillis", createdAtMillis)
        val lastLoginAtShamsi = obj.optString("lastLoginAtShamsi", createdAtShamsi).ifBlank { createdAtShamsi }
        val authToken = obj.optString("authToken").takeIf { it.isNotBlank() && it != "null" }

        return StoredUserWorkspace(
            userId = obj.getString("userId"),
            fullName = obj.optString("fullName"),
            phoneOrEmail = obj.optString("phoneOrEmail"),
            normalizedKey = obj.optString("normalizedKey"),
            passwordHash = obj.optString("passwordHash"),
            storeProfile = decodeStore(obj.optJSONObject("storeProfile") ?: JSONObject()),
            customers = customers,
            catalogItems = catalog,
            documents = docs,
            nextSequence = obj.optInt("nextSequence", 1001),
            subscriptionState = decodeSubscription(obj.optJSONObject("subscriptionState") ?: JSONObject()),
            lastQuotaDay = obj.optString("lastQuotaDay", todayStr),
            isAdmin = obj.optBoolean("isAdmin", false),
            createdAtMillis = createdAtMillis,
            createdAtShamsi = createdAtShamsi,
            lastLoginAtMillis = lastLoginAtMillis,
            lastLoginAtShamsi = lastLoginAtShamsi,
            authToken = authToken
        )
    }

    private fun encodeStore(s: StoreProfile) = JSONObject().apply {
        put("storeName", s.storeName)
        put("guildName", s.guildName)
        put("ownerName", s.ownerName)
        put("phone", s.phone)
        put("mobile", s.mobile)
        put("economicCode", s.economicCode)
        put("nationalId", s.nationalId)
        put("postalCode", s.postalCode)
        put("address", s.address)
        put("logoUri", s.logoUri ?: JSONObject.NULL)
        put("stampUri", s.stampUri ?: JSONObject.NULL)
        put("useBuiltInStamp", s.useBuiltInStamp)
        put("sellerSignatureUri", s.sellerSignatureUri ?: JSONObject.NULL)
        put("sellerSignatureStrokes", encodeStrokes(s.sellerSignatureStrokes))
        put("defaultTaxPercent", s.defaultTaxPercent)
        put("defaultValidityDays", s.defaultValidityDays)
        put("defaultNotes", s.defaultNotes)
    }

    private fun decodeStore(o: JSONObject) = StoreProfile(
        storeName = o.optString("storeName"),
        guildName = o.optString("guildName"),
        ownerName = o.optString("ownerName"),
        phone = o.optString("phone"),
        mobile = o.optString("mobile"),
        economicCode = o.optString("economicCode"),
        nationalId = o.optString("nationalId"),
        postalCode = o.optString("postalCode"),
        address = o.optString("address"),
        logoUri = o.optString("logoUri").takeIf { it.isNotBlank() && it != "null" },
        stampUri = o.optString("stampUri").takeIf { it.isNotBlank() && it != "null" },
        useBuiltInStamp = o.optBoolean("useBuiltInStamp", false),
        sellerSignatureUri = o.optString("sellerSignatureUri").takeIf { it.isNotBlank() && it != "null" },
        sellerSignatureStrokes = decodeStrokes(o.optJSONArray("sellerSignatureStrokes")),
        defaultTaxPercent = o.optDouble("defaultTaxPercent", 9.0),
        defaultValidityDays = o.optInt("defaultValidityDays", 7),
        defaultNotes = o.optString("defaultNotes", "")
    )

    private fun encodeCustomer(c: Customer) = JSONObject().apply {
        put("id", c.id)
        put("fullName", c.fullName)
        put("companyName", c.companyName)
        put("phone", c.phone)
        put("nationalOrEconomicCode", c.nationalOrEconomicCode)
        put("address", c.address)
        put("notes", c.notes)
        put("createdYear", c.createdAtShamsi.year)
        put("createdMonth", c.createdAtShamsi.month)
        put("createdDay", c.createdAtShamsi.day)
    }

    private fun decodeCustomer(o: JSONObject): Customer {
        val today = ShamsiDateUtils.today()
        return Customer(
            id = o.optString("id"),
            fullName = o.optString("fullName"),
            companyName = o.optString("companyName"),
            phone = o.optString("phone"),
            nationalOrEconomicCode = o.optString("nationalOrEconomicCode"),
            address = o.optString("address"),
            notes = o.optString("notes"),
            createdAtShamsi = ShamsiDateUtils.ShamsiDate(
                year = o.optInt("createdYear", today.year),
                month = o.optInt("createdMonth", today.month),
                day = o.optInt("createdDay", today.day)
            )
        )
    }

    private fun encodeCatalogItem(it: CatalogItem) = JSONObject().apply {
        put("id", it.id)
        put("title", it.title)
        put("sku", it.sku)
        put("unit", it.unit)
        put("unitPrice", it.unitPrice)
        put("type", it.type.name)
        put("description", it.description)
    }

    private fun decodeCatalogItem(o: JSONObject) = CatalogItem(
        id = o.optString("id"),
        title = o.optString("title"),
        sku = o.optString("sku"),
        unit = o.optString("unit", "عدد"),
        unitPrice = o.optLong("unitPrice", 0L),
        type = runCatching { CatalogItemType.valueOf(o.optString("type")) }.getOrDefault(CatalogItemType.PRODUCT),
        description = o.optString("description")
    )

    private fun encodeDocument(d: QuoteDocument) = JSONObject().apply {
        put("id", d.id)
        put("documentNumber", d.documentNumber)
        put("type", d.type.name)
        put("status", d.status.name)
        put("customer", encodeCustomer(d.customer))
        put("issueYear", d.issueDateShamsi.year)
        put("issueMonth", d.issueDateShamsi.month)
        put("issueDay", d.issueDateShamsi.day)
        put("validityDays", d.validityDays)
        put("items", JSONArray().apply {
            d.items.forEach { li ->
                put(JSONObject().apply {
                    put("id", li.id)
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
        put("signedAtShamsi", d.signedAtShamsi)
        put("createdAtMillis", d.createdAtMillis)
    }

    private fun decodeDocument(o: JSONObject): QuoteDocument {
        val today = ShamsiDateUtils.today()
        val itemsArr = o.optJSONArray("items") ?: JSONArray()
        val items = List(itemsArr.length()) { idx ->
            val li = itemsArr.getJSONObject(idx)
            DocumentLineItem(
                id = li.optString("id"),
                catalogItemId = li.optString("catalogItemId").takeIf { it.isNotBlank() && it != "null" },
                title = li.optString("title"),
                unit = li.optString("unit", "عدد"),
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
            issueDateShamsi = ShamsiDateUtils.ShamsiDate(
                year = o.optInt("issueYear", today.year),
                month = o.optInt("issueMonth", today.month),
                day = o.optInt("issueDay", today.day)
            ),
            validityDays = o.optInt("validityDays", 7),
            items = items,
            invoiceDiscount = o.optLong("invoiceDiscount", 0L),
            taxPercent = o.optDouble("taxPercent", 9.0),
            extraFee = o.optLong("extraFee", 0L),
            notes = o.optString("notes", ""),
            templateId = o.optString("templateId", "tpl_formal"),
            includeLogo = o.optBoolean("includeLogo", true),
            includeStamp = o.optBoolean("includeStamp", true),
            signatureStrokes = decodeStrokes(o.optJSONArray("signatureStrokes")),
            signerName = o.optString("signerName"),
            signedAtShamsi = o.optString("signedAtShamsi"),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
        )
    }

    private fun encodeSubscription(sub: SubscriptionState) = JSONObject().apply {
        put("activePlan", sub.activePlan.name)
        put("dailyFreeLimit", sub.dailyFreeLimit)
        put("finalizedTodayCount", sub.finalizedTodayCount)
        put("planExpiryShamsi", sub.planExpiryShamsi)
        put("planStartedAtMillis", sub.planStartedAtMillis ?: JSONObject.NULL)
        put("planExpiresAtMillis", sub.planExpiresAtMillis ?: JSONObject.NULL)
        put("lastExpiredPlan", sub.lastExpiredPlan?.name ?: JSONObject.NULL)
    }

    private fun decodeSubscription(o: JSONObject): SubscriptionState {
        val startedAt = o.optLong("planStartedAtMillis", 0L).takeIf { it > 0L }
        val expiresAt = o.optLong("planExpiresAtMillis", 0L).takeIf { it > 0L }
        val lastExp = o.optString("lastExpiredPlan").takeIf { it.isNotBlank() && it != "null" }
            ?.let { runCatching { SubscriptionPlan.valueOf(it) }.getOrNull() }
        return SubscriptionState(
            activePlan = runCatching { SubscriptionPlan.valueOf(o.optString("activePlan")) }
                .getOrDefault(SubscriptionPlan.FREE),
            dailyFreeLimit = o.optInt("dailyFreeLimit", 1),
            finalizedTodayCount = o.optInt("finalizedTodayCount", 0),
            planExpiryShamsi = o.optString("planExpiryShamsi", "نامحدود (رایگان)"),
            planStartedAtMillis = startedAt,
            planExpiresAtMillis = expiresAt,
            lastExpiredPlan = lastExp
        )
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

    companion object {
        private const val PREFS_NAME = "quotepro_accounts_prefs_v2"
        private const val KEY_ACTIVE_USER_ID = "active_user_id"
        private const val KEY_WORKSPACES_JSON = "workspaces_json"
    }
}
