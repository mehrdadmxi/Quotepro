package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalAccountStorage
import com.example.data.mock.MockAdminRepository
import com.example.data.mock.MockAuthRepository
import com.example.data.mock.MockStoreRepository
import com.example.data.mock.WorkspaceCoordinator
import com.example.data.remote.BluPayPaymentGatewayService
import com.example.data.remote.CloudAccountService
import com.example.data.remote.CloudCallResult
import com.example.domain.model.SubscriptionPlan
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSyncRobolectricTest {

    private lateinit var server: HttpServer
    private var port: Int = 0
    private val requestsLog = CopyOnWriteArrayList<JSONObject>()
    private val remoteAccounts = mutableMapOf<String, JSONObject>()

    @Before
    fun setUp() {
        requestsLog.clear()
        remoteAccounts.clear()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        port = server.address.port

        server.createContext("/api/auth") { exchange ->
            val reqBody = exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val req = JSONObject(reqBody)
            requestsLog.add(req)
            val action = req.optString("action")

            val (status, respObj) = when (action) {
                "register" -> {
                    val identity = req.optString("phoneOrEmail").trim().lowercase()
                    if (remoteAccounts.containsKey(identity)) {
                        409 to JSONObject().put("ok", false).put("error", "حساب تکراری است.")
                    } else {
                        val uid = "usr_cloud_${remoteAccounts.size + 1}"
                        val ws = JSONObject()
                            .put("userId", uid)
                            .put("identity", identity)
                            .put("phoneOrEmail", req.optString("phoneOrEmail"))
                            .put("createdAtMillis", 1_760_000_000_000L)
                            .put("createdAtShamsi", "1405/09/10")
                            .put("lastLoginAtMillis", 1_760_000_000_000L)
                            .put("lastLoginAtShamsi", "1405/09/10")
                            .put(
                                "session",
                                JSONObject()
                                    .put("userId", uid)
                                    .put("fullName", req.optString("fullName"))
                                    .put("phoneOrEmail", req.optString("phoneOrEmail"))
                                    .put("isAdmin", false)
                            )
                            .put(
                                "store",
                                JSONObject()
                                    .put("storeName", req.optString("storeName"))
                                    .put("guildName", req.optString("guildName"))
                                    .put("ownerName", req.optString("fullName"))
                                    .put("mobile", req.optString("phoneOrEmail"))
                            )
                            .put("customers", JSONArray())
                            .put("catalog", JSONArray())
                            .put("documents", JSONArray())
                            .put("nextSeq", 1001)
                            .put(
                                "subscription",
                                JSONObject()
                                    .put("plan", "FREE")
                                    .put("dailyFreeLimit", 1)
                                    .put("finalizedToday", 0)
                                    .put("lastQuotaDay", "1405/09/10")
                            )
                            .put("_password", req.optString("password"))
                        remoteAccounts[identity] = ws
                        201 to JSONObject()
                            .put("ok", true)
                            .put("token", "tok_$identity")
                            .put("workspace", JSONObject(ws.toString()).apply { remove("_password") })
                    }
                }
                "login" -> {
                    val identity = req.optString("phoneOrEmail").trim().lowercase()
                    val pass = req.optString("password")
                    if (identity == "mehrdadmxi" && pass == "09367113091mM@") {
                        val adminWs = JSONObject()
                            .put("userId", "admin_mehrdadmxi")
                            .put("identity", "mehrdadmxi")
                            .put("phoneOrEmail", "mehrdadmxi")
                            .put("createdAtMillis", 1_760_000_000_000L)
                            .put("createdAtShamsi", "1405/09/10")
                            .put("lastLoginAtMillis", 1_760_000_000_000L)
                            .put("lastLoginAtShamsi", "1405/09/10")
                            .put(
                                "session",
                                JSONObject()
                                    .put("userId", "admin_mehrdadmxi")
                                    .put("fullName", "مدیریت سیستم QuotePro")
                                    .put("phoneOrEmail", "mehrdadmxi")
                                    .put("isAdmin", true)
                            )
                            .put(
                                "store",
                                JSONObject()
                                    .put("storeName", "مدیریت QuotePro")
                                    .put("guildName", "مدیریت پلتفرم")
                                    .put("ownerName", "ادمین سیستم")
                            )
                            .put("customers", JSONArray())
                            .put("catalog", JSONArray())
                            .put("documents", JSONArray())
                            .put("nextSeq", 1001)
                            .put(
                                "subscription",
                                JSONObject()
                                    .put("plan", "YEARLY")
                                    .put("dailyFreeLimit", 1)
                                    .put("finalizedToday", 0)
                                    .put("lastQuotaDay", "1405/09/10")
                            )
                        200 to JSONObject()
                            .put("ok", true)
                            .put("token", "tok_admin")
                            .put("workspace", adminWs)
                    } else {
                        val stored = remoteAccounts[identity]
                        when {
                            stored == null -> 404 to JSONObject().put("ok", false).put("error", "یافت نشد")
                            stored.optBoolean("_expired", false) -> 410 to JSONObject()
                                .put("ok", false)
                                .put("code", "account_expired")
                                .put("error", "حساب شما به دلیل عدم ورود به مدت یک سال حذف شده است.")
                            stored.optString("_password") != pass -> 401 to JSONObject()
                                .put("ok", false)
                                .put("error", "رمز عبور نادرست است.")
                            else -> 200 to JSONObject()
                                .put("ok", true)
                                .put("token", "tok_$identity")
                                .put("workspace", JSONObject(stored.toString()).apply {
                                    remove("_password")
                                    remove("_expired")
                                })
                        }
                    }
                }
                "sync_save" -> {
                    val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
                    val identity = auth.removePrefix("Bearer tok_").trim()
                    val existing = remoteAccounts[identity]
                    if (existing == null) {
                        404 to JSONObject().put("ok", false).put("error", "حساب یافت نشد")
                    } else {
                        val incoming = req.getJSONObject("workspace")
                        existing.put("store", incoming.getJSONObject("store"))
                        existing.put("customers", incoming.getJSONArray("customers"))
                        existing.put("catalog", incoming.getJSONArray("catalog"))
                        existing.put("documents", incoming.getJSONArray("documents"))
                        existing.put("nextSeq", incoming.optInt("nextSeq", 1001))
                        200 to JSONObject()
                            .put("ok", true)
                            .put("workspace", JSONObject(existing.toString()).apply { remove("_password") })
                    }
                }
                "sync_get" -> {
                    val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
                    val identity = auth.removePrefix("Bearer tok_").trim()
                    val existing = remoteAccounts[identity]
                    if (existing == null) {
                        404 to JSONObject().put("ok", false).put("error", "حساب یافت نشد")
                    } else {
                        200 to JSONObject()
                            .put("ok", true)
                            .put("workspace", JSONObject(existing.toString()).apply { remove("_password") })
                    }
                }
                "admin_list" -> {
                    val list = JSONArray()
                    remoteAccounts.values.forEach { ws ->
                        list.put(JSONObject(ws.toString()).apply { remove("_password") })
                    }
                    200 to JSONObject().put("ok", true).put("accounts", list)
                }
                "admin_update_plan" -> {
                    val targetId = req.optString("targetUserId")
                    val plan = req.optString("plan")
                    val target = remoteAccounts.values.firstOrNull { it.optString("userId") == targetId }
                    if (target == null) {
                        404 to JSONObject().put("ok", false).put("error", "کاربر یافت نشد")
                    } else {
                        target.getJSONObject("subscription").put("plan", plan)
                        200 to JSONObject().put("ok", true)
                    }
                }
                else -> 400 to JSONObject().put("ok", false).put("error", "bad action")
            }

            val bytes = respObj.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }

        server.createContext("/api/payment") { exchange ->
            val reqBody = exchange.requestBody.bufferedReader(Charsets.UTF_8).readText()
            val req = JSONObject(reqBody)
            val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
            val identity = auth.removePrefix("Bearer tok_").trim()
            val existing = remoteAccounts[identity]
            val action = req.optString("action")

            val (status, respObj) = when {
                existing == null -> 401 to JSONObject().put("ok", false).put("error", "unauthorized")
                action == "create_checkout" -> {
                    val plan = req.optString("plan", "MONTHLY")
                    val amountUsd = if (plan == "YEARLY") "5.00" else "0.67"
                    val buttonUrl = if (plan == "YEARLY") {
                        "https://blupay.me/buttons/oQminhM2CO"
                    } else {
                        "https://blupay.me/buttons/oEFHmnUm6S"
                    }
                    val orderId = "qp_ord_test_$plan"
                    existing.put("_pendingOrderId", orderId)
                    existing.put("_pendingPlan", plan)
                    200 to JSONObject()
                        .put("ok", true)
                        .put("orderId", orderId)
                        .put("plan", plan)
                        .put("amountUsd", amountUsd)
                        .put("checkoutUrl", buttonUrl)
                }
                action == "check_order" -> {
                    val paid = existing.optBoolean("_orderPaid", false)
                    val plan = existing.optString("_pendingPlan", "MONTHLY")
                    if (paid) {
                        val sub = existing.getJSONObject("subscription")
                        val now = System.currentTimeMillis()
                        val dur = if (plan == "YEARLY") 365L * 86_400_000L else 30L * 86_400_000L
                        sub.put("plan", plan)
                        sub.put("planStartedAtMillis", now)
                        sub.put("planExpiresAtMillis", now + dur)
                        sub.put("planExpiryShamsi", "1406/09/10")
                    }
                    200 to JSONObject()
                        .put("ok", true)
                        .put("status", if (paid) "PAID" else "PENDING")
                        .put("orderId", req.optString("orderId"))
                        .put("plan", plan)
                        .put("workspace", JSONObject(existing.toString()).apply { remove("_password") })
                }
                else -> 400 to JSONObject().put("ok", false).put("error", "bad action")
            }

            val bytes = respObj.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun websiteRegisteredUser_canSignInAndSyncOnAndroidApp() = runBlocking {
        // شبیه‌سازی کاربر ثبت‌نام‌شده در وب‌سایت (با مشتری، سند و لوگوی فروشگاه ذخیره شده در سرور)
        remoteAccounts["webuser@example.com"] = JSONObject()
            .put("userId", "usr_web_101")
            .put("identity", "webuser@example.com")
            .put("phoneOrEmail", "webuser@example.com")
            .put("_password", "WebPass@2026")
            .put("createdAtMillis", 1_760_000_000_000L)
            .put("createdAtShamsi", "1405/09/10")
            .put("lastLoginAtMillis", 1_760_000_000_000L)
            .put("lastLoginAtShamsi", "1405/09/10")
            .put(
                "session",
                JSONObject()
                    .put("userId", "usr_web_101")
                    .put("fullName", "زهرا احمدی")
                    .put("phoneOrEmail", "webuser@example.com")
                    .put("isAdmin", false)
            )
            .put(
                "store",
                JSONObject()
                    .put("storeName", "تجهیزات پزشکی آریا")
                    .put("guildName", "تجهیزات پزشکی")
                    .put("ownerName", "زهرا احمدی")
                    .put("address", "تهران، خیابان ولیعصر")
                    // یک PNG 1x1 معتبر در قالب Data URL برای آزمون همگام‌سازی لوگو
                    .put(
                        "logoDataUrl",
                        "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
                    )
            )
            .put(
                "customers",
                JSONArray().put(
                    JSONObject()
                        .put("id", "cust_web_1")
                        .put("fullName", "کلینیک مهر")
                        .put("phone", "09120009988")
                        .put("createdAt", JSONObject().put("year", 1405).put("month", 9).put("day", 10))
                )
            )
            .put(
                "catalog",
                JSONArray().put(
                    JSONObject()
                        .put("id", "cat_web_1")
                        .put("title", "دستگاه فشارسنج دیجیتال")
                        .put("unit", "دستگاه")
                        .put("unitPrice", 3_500_000L)
                        .put("type", "PRODUCT")
                )
            )
            .put(
                "documents",
                JSONArray().put(
                    JSONObject()
                        .put("id", "doc_web_1")
                        .put("documentNumber", "QP-1405-1001")
                        .put("type", "PROFORMA")
                        .put("status", "FINALIZED")
                        .put(
                            "customer",
                            JSONObject().put("id", "cust_web_1").put("fullName", "کلینیک مهر").put("phone", "09120009988")
                        )
                        .put("issueDate", JSONObject().put("year", 1405).put("month", 9).put("day", 10))
                        .put("validityDays", 7)
                        .put(
                            "items",
                            JSONArray().put(
                                JSONObject()
                                    .put("id", "li_1")
                                    .put("title", "دستگاه فشارسنج دیجیتال")
                                    .put("unit", "دستگاه")
                                    .put("quantity", 2.0)
                                    .put("unitPrice", 3_500_000L)
                            )
                        )
                )
            )
            .put("nextSeq", 1002)
            .put(
                "subscription",
                JSONObject()
                    .put("plan", "MONTHLY")
                    .put("dailyFreeLimit", 1)
                    .put("finalizedToday", 0)
                    .put("lastQuotaDay", "1405/09/10")
            )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = LocalAccountStorage(context)
        val cloudService = CloudAccountService(baseUrls = listOf("http://127.0.0.1:$port"))
        val coordinator = WorkspaceCoordinator(storage = storage, cloudService = cloudService)
        val authRepo = MockAuthRepository(coordinator)
        val storeRepo = MockStoreRepository(coordinator)
        val adminRepo = MockAdminRepository(coordinator)

        // ورود با همان ایمیل و رمز عبور قوی ثبت‌شده در وب‌سایت روی اپ اندروید
        val signInRes = authRepo.signIn("WebUser@Example.com", "WebPass@2026")
        assertTrue("Expected cloud sign-in to succeed: ${signInRes.exceptionOrNull()}", signInRes.isSuccess)
        assertEquals("زهرا احمدی", signInRes.getOrThrow().fullName)
        assertEquals("تجهیزات پزشکی آریا", storeRepo.storeProfile.value.storeName)
        assertEquals("تهران، خیابان ولیعصر", storeRepo.storeProfile.value.address)
        assertNotNull("Expected logoDataUrl from web to materialize locally", storeRepo.storeProfile.value.logoUri)
        assertEquals(1, coordinator.customersFlow.value.size)
        assertEquals(1, coordinator.catalogFlow.value.size)
        assertEquals(1, coordinator.documentsFlow.value.size)
        assertEquals(SubscriptionPlan.MONTHLY, coordinator.subscriptionFlow.value.activePlan)

        // همگام‌سازی ذخیره از اپ به سرور
        val ws = storage.loadAllWorkspaces()["usr_web_101"]!!
        val saveRes = cloudService.syncSave("tok_webuser@example.com", ws.copy(nextSequence = 1015), storage)
        assertTrue(saveRes is CloudCallResult.Success)
        assertEquals(1015, remoteAccounts["webuser@example.com"]?.optInt("nextSeq"))

        // خروج و ورود با ادمین برای مشاهده و تغییر طرح کاربر ابری
        authRepo.signOut()
        assertTrue(authRepo.signIn("mehrdadmxi", "09367113091mM@").isSuccess)
        adminRepo.refreshAccounts()
        assertTrue(adminRepo.accounts.value.any { it.userId == "usr_web_101" })
        assertTrue(adminRepo.updateUserSubscription("usr_web_101", SubscriptionPlan.YEARLY).isSuccess)
        assertEquals("YEARLY", remoteAccounts["webuser@example.com"]?.getJSONObject("subscription")?.optString("plan"))

        // بررسی رفتار سرور هنگام انقضای ۳۶۵ روزه حساب
        authRepo.signOut()
        remoteAccounts["webuser@example.com"]?.put("_expired", true)
        val expiredRes = authRepo.signIn("webuser@example.com", "WebPass@2026")
        assertFalse(expiredRes.isSuccess)
    }

    @Test
    fun blupayPaymentGateway_createsCheckoutAndActivatesSubscriptionOnPaidOrder() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = LocalAccountStorage(context)
        val cloudService = CloudAccountService(baseUrls = listOf("http://127.0.0.1:$port"))
        val coordinator = WorkspaceCoordinator(storage = storage, cloudService = cloudService)
        val authRepo = MockAuthRepository(coordinator)
        val gateway = BluPayPaymentGatewayService(coordinator, cloudService)

        val regRes = authRepo.register(
            fullName = "مهرداد محمدی",
            storeName = "فروشگاه نمونه",
            guildName = "کالای دیجیتال",
            phoneOrEmail = "09129998877",
            password = "PayUser@2026"
        )
        assertTrue(regRes.isSuccess)
        assertEquals(SubscriptionPlan.FREE, coordinator.subscriptionFlow.value.activePlan)

        val monthlyCheckout = gateway.createPlanCheckout(SubscriptionPlan.MONTHLY)
        assertTrue(monthlyCheckout.isSuccess)
        val session = monthlyCheckout.getOrThrow()
        assertEquals("0.67", session.amountUsd)
        assertEquals("https://blupay.me/buttons/oEFHmnUm6S", session.checkoutUrl)

        // پیش از تایید وب‌هوک، اشتراک هنوز FREE است
        val beforePay = gateway.checkOrderStatus(session.orderId).getOrThrow()
        assertFalse(beforePay.isPaid)
        assertEquals(SubscriptionPlan.FREE, coordinator.subscriptionFlow.value.activePlan)

        // پس از تایید پرداخت توسط وب‌هوک روی سرور
        remoteAccounts["09129998877"]?.put("_orderPaid", true)
        val afterPay = gateway.checkOrderStatus(session.orderId).getOrThrow()
        assertTrue(afterPay.isPaid)
        assertEquals(SubscriptionPlan.MONTHLY, coordinator.subscriptionFlow.value.activePlan)
        assertNotNull(coordinator.subscriptionFlow.value.planExpiresAtMillis)

        // اگر مدت ۳۰ روز سپری شده باشد، بلافاصله پلن غیرفعال می‌شود
        val expiredNow = coordinator.subscriptionFlow.value.planExpiresAtMillis!! + 1_000L
        assertTrue(coordinator.enforceSubscriptionExpiry(expiredNow))
        assertEquals(SubscriptionPlan.FREE, coordinator.subscriptionFlow.value.activePlan)

        val yearlyCheckout = gateway.createPlanCheckout(SubscriptionPlan.YEARLY).getOrThrow()
        assertEquals("5.00", yearlyCheckout.amountUsd)
        assertEquals("https://blupay.me/buttons/oQminhM2CO", yearlyCheckout.checkoutUrl)
    }
}
