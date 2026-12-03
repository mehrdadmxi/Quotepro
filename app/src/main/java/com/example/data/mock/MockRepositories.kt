package com.example.data.mock

import com.example.core.util.PasswordStrengthValidator
import com.example.core.util.ShamsiDateUtils
import com.example.data.local.LocalAccountStorage
import com.example.data.local.StoredUserWorkspace
import com.example.data.remote.CloudAccountService
import com.example.data.remote.CloudCallResult
import com.example.domain.model.CatalogItem
import com.example.domain.model.Customer
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionState
import com.example.domain.model.UserSession
import com.example.domain.repository.AdminAccountSummary
import com.example.domain.repository.AdminRepository
import com.example.domain.repository.AuthRepository
import com.example.domain.repository.CatalogRepository
import com.example.domain.repository.CustomerRepository
import com.example.domain.repository.DocumentRepository
import com.example.domain.repository.OnlineVerificationLinkService
import com.example.domain.repository.PaymentGatewayService
import com.example.domain.repository.PdfExportService
import com.example.domain.repository.StoreRepository
import com.example.domain.repository.SubscriptionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * هماهنگ‌کننده فضای کاری مجزا برای هر کاربر ثبت‌نام‌شده.
 * از ذخیره‌سازی محلی در اندروید و همگام‌سازی مشترک ابری با وب‌سایت quotepro.ir پشتیبانی می‌کند.
 */
class WorkspaceCoordinator(
    private val storage: LocalAccountStorage? = null,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val cloudService: CloudAccountService? = null
) {
    private val cloudScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val workspaces = mutableMapOf<String, StoredUserWorkspace>()
    private var activeUserId: String? = null

    val sessionFlow = MutableStateFlow<UserSession?>(null)
    val expiredAccountNoticeFlow = MutableStateFlow<String?>(null)
    val storeProfileFlow = MutableStateFlow(StoreProfile())
    val customersFlow = MutableStateFlow<List<Customer>>(emptyList())
    val catalogFlow = MutableStateFlow<List<CatalogItem>>(emptyList())
    val documentsFlow = MutableStateFlow<List<QuoteDocument>>(emptyList())
    val subscriptionFlow = MutableStateFlow(SubscriptionState())
    val adminAccountsFlow = MutableStateFlow<List<AdminAccountSummary>>(emptyList())
    val sequenceCounter = AtomicInteger(1001)

    init {
        if (storage != null) {
            workspaces.putAll(storage.loadAllWorkspaces())
            purgeInactiveAccounts()
            val savedUid = storage.getActiveUserId()
            if (savedUid != null && workspaces.containsKey(savedUid)) {
                touchAndActivateWorkspace(savedUid)
                if (cloudService != null && !workspaces[savedUid]?.authToken.isNullOrBlank()) {
                    cloudScope.launch { refreshActiveWorkspaceFromCloud() }
                }
            }
        }
        refreshAdminAccounts()
    }

    suspend fun refreshActiveWorkspaceFromCloud() {
        val service = cloudService ?: return
        val uid = activeUserId ?: return
        val existing = workspaces[uid] ?: return
        val token = existing.authToken?.takeIf { it.isNotBlank() } ?: return
        when (val res = service.syncGet(token, existing.passwordHash, storage)) {
            is CloudCallResult.Success -> {
                val synced = res.value
                workspaces[synced.userId] = synced
                if (activeUserId == uid) {
                    activateWorkspace(synced)
                }
                storage?.saveAllWorkspaces(workspaces)
                refreshAdminAccounts()
            }
            is CloudCallResult.ServerError -> {
                if (res.httpCode == 410 || res.code == "account_expired") {
                    workspaces.remove(uid)
                    storage?.deleteWorkspaceAssets(existing, workspaces.values)
                    if (activeUserId == uid) {
                        clearActiveSessionInMemory()
                        storage?.setActiveUserId(null)
                    }
                    expiredAccountNoticeFlow.value = res.message
                    storage?.saveAllWorkspaces(workspaces)
                    refreshAdminAccounts()
                }
            }
            is CloudCallResult.NetworkFailure -> Unit
        }
    }

    fun activeAuthToken(): String? = activeUserId?.let { workspaces[it]?.authToken }

    fun activePasswordHash(): String = activeUserId?.let { workspaces[it]?.passwordHash }.orEmpty()

    fun localStorage(): LocalAccountStorage? = storage

    fun applySyncedWorkspace(ws: StoredUserWorkspace) {
        val checked = downgradeIfPlanExpired(ws, nowProvider())
        workspaces[checked.userId] = checked
        if (activeUserId == checked.userId || activeUserId == null) {
            activateWorkspace(checked)
        }
        storage?.saveAllWorkspaces(workspaces)
        refreshAdminAccounts()
    }

    private fun downgradeIfPlanExpired(
        ws: StoredUserWorkspace,
        nowMillis: Long = nowProvider()
    ): StoredUserWorkspace {
        if (ws.isAdmin || ws.normalizedKey == ADMIN_PHONE_KEY) return ws
        val sub = ws.subscriptionState
        val expiresAt = sub.planExpiresAtMillis ?: return ws
        if (sub.activePlan != SubscriptionPlan.FREE && expiresAt > 0L && nowMillis >= expiresAt) {
            return ws.copy(
                subscriptionState = sub.copy(
                    activePlan = SubscriptionPlan.FREE,
                    planExpiryShamsi = "نامحدود (رایگان)",
                    planStartedAtMillis = null,
                    planExpiresAtMillis = null,
                    lastExpiredPlan = sub.activePlan
                )
            )
        }
        return ws
    }

    fun enforceSubscriptionExpiry(nowMillis: Long = nowProvider()): Boolean {
        val uid = activeUserId ?: return false
        val existing = workspaces[uid] ?: return false
        val currentSub = subscriptionFlow.value
        val candidate = existing.copy(subscriptionState = currentSub)
        val downgraded = downgradeIfPlanExpired(candidate, nowMillis)
        if (downgraded.subscriptionState != currentSub) {
            workspaces[uid] = downgraded
            subscriptionFlow.value = downgraded.subscriptionState
            storage?.saveAllWorkspaces(workspaces)
            refreshAdminAccounts()
            return true
        }
        return false
    }

    /**
     * حذف خودکار حساب‌های غیرفعال که بیش از ۱ سال (۳۶۵ روز) وارد پروژه نشده‌اند.
     */
    fun purgeInactiveAccounts(nowMillis: Long = nowProvider()): Int {
        val expiredEntries = workspaces.values.filter { ws ->
            !ws.isAdmin &&
                ws.normalizedKey != ADMIN_PHONE_KEY &&
                nowMillis - ws.lastLoginAtMillis >= INACTIVITY_EXPIRY_MILLIS
        }
        if (expiredEntries.isEmpty()) return 0

        val activeExpired = activeUserId != null && expiredEntries.any { it.userId == activeUserId }
        expiredEntries.forEach { removed ->
            workspaces.remove(removed.userId)
        }
        expiredEntries.forEach { removed ->
            storage?.deleteWorkspaceAssets(removed, workspaces.values)
        }
        if (activeExpired) {
            clearActiveSessionInMemory()
            storage?.setActiveUserId(null)
            expiredAccountNoticeFlow.value =
                "حساب کاربری شما به دلیل عدم ورود به مدت یک سال (۳۶۵ روز) به‌صورت خودکار حذف شد."
        }
        storage?.saveAllWorkspaces(workspaces)
        refreshAdminAccounts()
        return expiredEntries.size
    }

    private fun clearActiveSessionInMemory() {
        activeUserId = null
        sessionFlow.value = null
        storeProfileFlow.value = StoreProfile()
        customersFlow.value = emptyList()
        catalogFlow.value = emptyList()
        documentsFlow.value = emptyList()
        subscriptionFlow.value = SubscriptionState()
        sequenceCounter.set(1001)
    }

    private fun refreshAdminAccounts() {
        adminAccountsFlow.value = workspaces.values
            .sortedWith(compareByDescending<StoredUserWorkspace> { it.isAdmin }.thenByDescending { it.documents.size })
            .map { ws ->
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

    private fun normalizeKey(phoneOrEmail: String): String =
        ShamsiDateUtils.toEnglishDigits(phoneOrEmail).trim().lowercase()

    private fun hashPassword(password: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(password.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun touchAndActivateWorkspace(userId: String) {
        val existing = workspaces[userId] ?: return
        val nowMillis = nowProvider()
        val todayStr = ShamsiDateUtils.today().toNumericString()
        val updated = downgradeIfPlanExpired(
            existing.copy(
                lastLoginAtMillis = nowMillis,
                lastLoginAtShamsi = todayStr
            ),
            nowMillis
        )
        workspaces[userId] = updated
        storage?.saveAllWorkspaces(workspaces)
        activateWorkspace(updated)
    }

    private fun activateWorkspace(ws: StoredUserWorkspace) {
        val checked = downgradeIfPlanExpired(ws, nowProvider())
        workspaces[checked.userId] = checked
        activeUserId = checked.userId
        sessionFlow.value = checked.toUserSession()
        storeProfileFlow.value = checked.storeProfile
        customersFlow.value = checked.customers
        catalogFlow.value = checked.catalogItems
        documentsFlow.value = checked.documents
        subscriptionFlow.value = checked.subscriptionState
        sequenceCounter.set(checked.nextSequence.coerceAtLeast(1001))
        storage?.setActiveUserId(checked.userId)
    }

    fun persistCurrentWorkspace() {
        val uid = activeUserId ?: return
        val existing = workspaces[uid] ?: return
        val nowMillis = nowProvider()
        val todayStr = ShamsiDateUtils.today().toNumericString()
        val updated = downgradeIfPlanExpired(
            existing.copy(
                storeProfile = storeProfileFlow.value,
                customers = customersFlow.value,
                catalogItems = catalogFlow.value,
                documents = documentsFlow.value,
                nextSequence = sequenceCounter.get(),
                subscriptionState = subscriptionFlow.value,
                lastQuotaDay = todayStr,
                lastLoginAtMillis = maxOf(existing.lastLoginAtMillis, nowMillis),
                lastLoginAtShamsi = todayStr
            ),
            nowMillis
        )
        workspaces[uid] = updated
        subscriptionFlow.value = updated.subscriptionState
        sessionFlow.value = updated.toUserSession()
        storage?.saveAllWorkspaces(workspaces)
        refreshAdminAccounts()

        val service = cloudService
        val token = updated.authToken
        if (service != null && !token.isNullOrBlank()) {
            cloudScope.launch {
                val res = service.syncSave(token, updated, storage)
                if (res is CloudCallResult.Success) {
                    val serverSub = res.value.subscriptionState
                    val latest = workspaces[uid]
                    if (latest != null && latest.subscriptionState != serverSub) {
                        workspaces[uid] = latest.copy(subscriptionState = serverSub)
                        if (activeUserId == uid) {
                            subscriptionFlow.value = serverSub
                        }
                        storage?.saveAllWorkspaces(workspaces)
                    }
                }
            }
        }
    }

    fun copyMediaToStorage(uriString: String?, prefix: String): String? {
        if (uriString.isNullOrBlank()) return null
        return storage?.copyImageUriToInternalStorage(uriString, prefix) ?: uriString
    }

    suspend fun register(
        fullName: String,
        storeName: String,
        guildName: String,
        phoneOrEmail: String,
        password: String
    ): Result<UserSession> {
        purgeInactiveAccounts()

        val cleanName = fullName.trim()
        val cleanStore = storeName.trim()
        val cleanGuild = guildName.trim()
        val cleanContact = phoneOrEmail.trim()
        val key = normalizeKey(cleanContact)

        if (cleanName.isBlank() || cleanStore.isBlank() || cleanGuild.isBlank() || key.isBlank()) {
            return Result.failure(
                IllegalArgumentException("لطفاً نام مدیر، نام فروشگاه، نام صنف و شماره تماس/ایمیل را کامل وارد کنید.")
            )
        }
        val passwordCheck = PasswordStrengthValidator.validate(password)
        if (passwordCheck.isFailure) {
            return Result.failure(passwordCheck.exceptionOrNull()!!)
        }
        if (key == ADMIN_PHONE_KEY) {
            return Result.failure(
                IllegalArgumentException("این شماره تماس متعلق به مدیریت سیستم است و قابل ثبت‌نام مجدد نیست.")
            )
        }

        val localPassHash = hashPassword(password)
        val service = cloudService
        if (service != null) {
            return when (
                val res = service.register(
                    fullName = cleanName,
                    storeName = cleanStore,
                    guildName = cleanGuild,
                    phoneOrEmail = cleanContact,
                    password = password,
                    localPasswordHash = localPassHash,
                    storage = storage
                )
            ) {
                is CloudCallResult.Success -> {
                    val ws = res.value.workspace
                    workspaces.entries.removeAll { it.value.normalizedKey == ws.normalizedKey && it.key != ws.userId }
                    workspaces[ws.userId] = ws
                    expiredAccountNoticeFlow.value = null
                    activateWorkspace(ws)
                    storage?.saveAllWorkspaces(workspaces)
                    refreshAdminAccounts()
                    Result.success(ws.toUserSession())
                }
                is CloudCallResult.ServerError -> Result.failure(IllegalArgumentException(res.message))
                is CloudCallResult.NetworkFailure -> Result.failure(
                    IllegalStateException("برای ثبت‌نام همگام با وب‌سایت، اتصال اینترنت را بررسی کنید.")
                )
            }
        }

        if (workspaces.values.any { it.normalizedKey == key }) {
            return Result.failure(
                IllegalArgumentException("این شماره موبایل یا ایمیل قبلاً ثبت‌نام شده است. لطفاً وارد حساب شوید.")
            )
        }

        val nowMillis = nowProvider()
        val todayStr = ShamsiDateUtils.today().toNumericString()
        val uid = "usr_${nowMillis}"
        val ws = StoredUserWorkspace(
            userId = uid,
            fullName = cleanName,
            phoneOrEmail = cleanContact,
            normalizedKey = key,
            passwordHash = localPassHash,
            storeProfile = StoreProfile(
                storeName = cleanStore,
                guildName = cleanGuild,
                ownerName = cleanName,
                mobile = cleanContact,
                defaultNotes = ""
            ),
            lastQuotaDay = todayStr,
            isAdmin = false,
            createdAtMillis = nowMillis,
            createdAtShamsi = todayStr,
            lastLoginAtMillis = nowMillis,
            lastLoginAtShamsi = todayStr
        )
        workspaces[uid] = ws
        expiredAccountNoticeFlow.value = null
        activateWorkspace(ws)
        storage?.saveAllWorkspaces(workspaces)
        refreshAdminAccounts()
        return Result.success(ws.toUserSession())
    }

    suspend fun signIn(phoneOrEmail: String, password: String): Result<UserSession> {
        val cleanContact = phoneOrEmail.trim()
        val key = normalizeKey(cleanContact)
        if (key.isBlank()) {
            return Result.failure(IllegalArgumentException("لطفاً شماره موبایل یا ایمیل را وارد کنید."))
        }
        val passwordCheck = PasswordStrengthValidator.validate(password)
        if (passwordCheck.isFailure) {
            return Result.failure(passwordCheck.exceptionOrNull()!!)
        }

        val localPassHash = hashPassword(password)
        val service = cloudService
        if (service != null) {
            when (
                val res = service.login(
                    phoneOrEmail = cleanContact,
                    password = password,
                    localPasswordHash = localPassHash,
                    storage = storage
                )
            ) {
                is CloudCallResult.Success -> {
                    val ws = res.value.workspace
                    workspaces.entries.removeAll { it.value.normalizedKey == ws.normalizedKey && it.key != ws.userId }
                    workspaces[ws.userId] = ws
                    expiredAccountNoticeFlow.value = null
                    activateWorkspace(ws)
                    storage?.saveAllWorkspaces(workspaces)
                    refreshAdminAccounts()
                    if (ws.isAdmin) {
                        cloudScope.launch { refreshAdminAccountsFromCloud() }
                    }
                    return Result.success(ws.toUserSession())
                }
                is CloudCallResult.ServerError -> {
                    if (res.httpCode == 410 || res.code == "account_expired") {
                        val staleIds = workspaces.values.filter { it.normalizedKey == key }.map { it.userId }
                        staleIds.forEach { id -> workspaces.remove(id) }
                        storage?.saveAllWorkspaces(workspaces)
                        refreshAdminAccounts()
                        expiredAccountNoticeFlow.value = res.message
                        return Result.failure(IllegalStateException(res.message))
                    }
                    if (res.httpCode != 503) {
                        return Result.failure(IllegalArgumentException(res.message))
                    }
                    // اگر KV هنوز متصل نیست و کاربر قبلاً روی این دستگاه ذخیره شده، ورود محلی مجاز است
                    val hasLocal = workspaces.values.any { it.normalizedKey == key } || key == ADMIN_PHONE_KEY
                    if (!hasLocal) {
                        return Result.failure(IllegalStateException(res.message))
                    }
                }
                is CloudCallResult.NetworkFailure -> {
                    val hasLocal = workspaces.values.any { it.normalizedKey == key } || key == ADMIN_PHONE_KEY
                    if (!hasLocal) {
                        return Result.failure(
                            IllegalStateException("اتصال به اینترنت برقرار نشد؛ برای ورود با حساب وب‌سایت، اینترنت را بررسی کنید.")
                        )
                    }
                }
            }
        }

        return signInLocal(key, password)
    }

    private fun signInLocal(key: String, password: String): Result<UserSession> {
        val nowMillis = nowProvider()
        if (key == ADMIN_PHONE_KEY) {
            if (hashPassword(password) != ADMIN_PASSWORD_SHA256) {
                return Result.failure(IllegalArgumentException("رمز عبور پنل مدیریت نادرست است."))
            }
            purgeInactiveAccounts(nowMillis)
            val todayStr = ShamsiDateUtils.today().toNumericString()
            val adminWs = workspaces.values.firstOrNull { it.normalizedKey == ADMIN_PHONE_KEY }
                ?: StoredUserWorkspace(
                    userId = ADMIN_USER_ID,
                    fullName = "مدیریت سیستم QuotePro",
                    phoneOrEmail = ADMIN_PHONE_KEY,
                    normalizedKey = ADMIN_PHONE_KEY,
                    passwordHash = ADMIN_PASSWORD_SHA256,
                    storeProfile = StoreProfile(
                        storeName = "مدیریت QuotePro",
                        guildName = "مدیریت پلتفرم",
                        ownerName = "ادمین سیستم",
                        mobile = ADMIN_PHONE_KEY,
                        defaultNotes = ""
                    ),
                    subscriptionState = SubscriptionState(
                        activePlan = SubscriptionPlan.YEARLY,
                        planExpiryShamsi = "نامحدود (ادمین)"
                    ),
                    isAdmin = true,
                    createdAtMillis = nowMillis,
                    createdAtShamsi = todayStr,
                    lastLoginAtMillis = nowMillis,
                    lastLoginAtShamsi = todayStr
                )
            val ensuredAdmin = adminWs.copy(
                isAdmin = true,
                lastLoginAtMillis = nowMillis,
                lastLoginAtShamsi = todayStr
            )
            workspaces[ensuredAdmin.userId] = ensuredAdmin
            expiredAccountNoticeFlow.value = null
            storage?.saveAllWorkspaces(workspaces)
            activateWorkspace(ensuredAdmin)
            refreshAdminAccounts()
            return Result.success(ensuredAdmin.toUserSession())
        }

        val candidateBeforePurge = workspaces.values.firstOrNull { it.normalizedKey == key }
        val wasExpired = candidateBeforePurge != null &&
            !candidateBeforePurge.isAdmin &&
            nowMillis - candidateBeforePurge.lastLoginAtMillis >= INACTIVITY_EXPIRY_MILLIS

        purgeInactiveAccounts(nowMillis)

        if (wasExpired) {
            return Result.failure(
                IllegalStateException("حساب کاربری شما به دلیل عدم ورود به مدت یک سال (۳۶۵ روز) حذف شده است. لطفاً مجدداً ثبت‌نام کنید.")
            )
        }

        val matched = workspaces.values.firstOrNull { it.normalizedKey == key }
            ?: return Result.failure(IllegalArgumentException("حسابی با این مشخصات یافت نشد. لطفاً ابتدا ثبت‌نام کنید."))
        if (matched.passwordHash != hashPassword(password)) {
            return Result.failure(IllegalArgumentException("رمز عبور نادرست است."))
        }
        expiredAccountNoticeFlow.value = null
        touchAndActivateWorkspace(matched.userId)
        refreshAdminAccounts()
        return Result.success(workspaces[matched.userId]!!.toUserSession())
    }

    suspend fun refreshAdminAccountsFromCloud() {
        val service = cloudService ?: return
        if (sessionFlow.value?.isAdmin != true) return
        val token = activeUserId?.let { workspaces[it]?.authToken } ?: return
        when (val res = service.adminListAccounts(token)) {
            is CloudCallResult.Success -> {
                adminAccountsFlow.value = res.value
            }
            else -> Unit
        }
    }

    suspend fun adminUpdateUserPlan(targetUserId: String, plan: SubscriptionPlan): Result<Unit> {
        if (sessionFlow.value?.isAdmin != true) {
            return Result.failure(SecurityException("دسترسی غیرمجاز: فقط ادمین سیستم مجاز به تغییر اشتراک است."))
        }
        val service = cloudService
        val token = activeUserId?.let { workspaces[it]?.authToken }
        if (service != null && !token.isNullOrBlank()) {
            when (val res = service.adminUpdatePlan(token, targetUserId, plan)) {
                is CloudCallResult.Success -> {
                    updateLocalTargetPlan(targetUserId, plan)
                    refreshAdminAccountsFromCloud()
                    return Result.success(Unit)
                }
                is CloudCallResult.ServerError -> {
                    if (res.httpCode != 503) {
                        return Result.failure(IllegalArgumentException(res.message))
                    }
                }
                is CloudCallResult.NetworkFailure -> {
                    return Result.failure(IllegalStateException(res.message))
                }
            }
        }
        return updateLocalTargetPlan(targetUserId, plan)
    }

    private fun updateLocalTargetPlan(targetUserId: String, plan: SubscriptionPlan): Result<Unit> {
        val target = workspaces[targetUserId]
            ?: return Result.failure(IllegalArgumentException("کاربر مورد نظر یافت نشد."))
        val nowMillis = nowProvider()
        val (expiry, startedAt, expiresAt) = when (plan) {
            SubscriptionPlan.FREE -> Triple("نامحدود (رایگان)", null, null)
            SubscriptionPlan.MONTHLY -> Triple(
                ShamsiDateUtils.addDaysFromToday(30).toNumericString(),
                nowMillis,
                nowMillis + PLAN_MONTHLY_MILLIS
            )
            SubscriptionPlan.YEARLY -> Triple(
                ShamsiDateUtils.addDaysFromToday(365).toNumericString(),
                nowMillis,
                nowMillis + PLAN_YEARLY_MILLIS
            )
        }
        val updatedSub = target.subscriptionState.copy(
            activePlan = plan,
            planExpiryShamsi = expiry,
            planStartedAtMillis = startedAt,
            planExpiresAtMillis = expiresAt,
            lastExpiredPlan = null
        )
        workspaces[targetUserId] = target.copy(subscriptionState = updatedSub)
        if (activeUserId == targetUserId) {
            subscriptionFlow.value = updatedSub
        }
        storage?.saveAllWorkspaces(workspaces)
        refreshAdminAccounts()
        return Result.success(Unit)
    }

    suspend fun adminResetUserQuota(targetUserId: String): Result<Unit> {
        if (sessionFlow.value?.isAdmin != true) {
            return Result.failure(SecurityException("دسترسی غیرمجاز: فقط ادمین سیستم مجاز به ریست سهمیه است."))
        }
        val service = cloudService
        val token = activeUserId?.let { workspaces[it]?.authToken }
        if (service != null && !token.isNullOrBlank()) {
            when (val res = service.adminResetQuota(token, targetUserId)) {
                is CloudCallResult.Success -> {
                    resetLocalTargetQuota(targetUserId)
                    refreshAdminAccountsFromCloud()
                    return Result.success(Unit)
                }
                is CloudCallResult.ServerError -> {
                    if (res.httpCode != 503) {
                        return Result.failure(IllegalArgumentException(res.message))
                    }
                }
                is CloudCallResult.NetworkFailure -> {
                    return Result.failure(IllegalStateException(res.message))
                }
            }
        }
        return resetLocalTargetQuota(targetUserId)
    }

    private fun resetLocalTargetQuota(targetUserId: String): Result<Unit> {
        val target = workspaces[targetUserId]
            ?: return Result.failure(IllegalArgumentException("کاربر مورد نظر یافت نشد."))
        val updatedSub = target.subscriptionState.copy(finalizedTodayCount = 0)
        workspaces[targetUserId] = target.copy(subscriptionState = updatedSub)
        if (activeUserId == targetUserId) {
            subscriptionFlow.value = updatedSub
        }
        storage?.saveAllWorkspaces(workspaces)
        refreshAdminAccounts()
        return Result.success(Unit)
    }

    fun clearExpiredAccountNotice() {
        expiredAccountNoticeFlow.value = null
    }

    fun signOut() {
        persistCurrentWorkspace()
        clearActiveSessionInMemory()
        storage?.setActiveUserId(null)
    }

    companion object {
        const val ADMIN_PHONE_KEY = "09145827568"
        const val INACTIVITY_EXPIRY_DAYS = 365L
        const val INACTIVITY_EXPIRY_MILLIS = INACTIVITY_EXPIRY_DAYS * 24L * 60L * 60L * 1000L
        const val PLAN_MONTHLY_MILLIS = 30L * 24L * 60L * 60L * 1000L
        const val PLAN_YEARLY_MILLIS = 365L * 24L * 60L * 60L * 1000L
        private const val ADMIN_USER_ID = "admin_09145827568"
        private const val ADMIN_PASSWORD_SHA256 =
            "602e5691a815434ab897732898b68507d1ad0d4a042e44b0de78f2b208307c2a"
    }
}

class MockAuthRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : AuthRepository {
    override val session: StateFlow<UserSession?> = coordinator.sessionFlow.asStateFlow()
    override val expiredAccountNotice: StateFlow<String?> = coordinator.expiredAccountNoticeFlow.asStateFlow()

    override fun clearExpiredAccountNotice() {
        coordinator.clearExpiredAccountNotice()
    }

    override suspend fun signIn(phoneOrEmail: String, password: String): Result<UserSession> =
        coordinator.signIn(phoneOrEmail, password)

    override suspend fun register(
        fullName: String,
        storeName: String,
        guildName: String,
        phoneOrEmail: String,
        password: String
    ): Result<UserSession> = coordinator.register(fullName, storeName, guildName, phoneOrEmail, password)

    override suspend fun signOut() {
        coordinator.signOut()
    }
}

class MockStoreRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : StoreRepository {
    override val storeProfile: StateFlow<StoreProfile> = coordinator.storeProfileFlow.asStateFlow()

    override suspend fun updateStoreProfile(profile: StoreProfile) {
        val persistedLogo = coordinator.copyMediaToStorage(profile.logoUri, "logo")
        val persistedStamp = coordinator.copyMediaToStorage(profile.stampUri, "stamp")
        val persistedSig = coordinator.copyMediaToStorage(profile.sellerSignatureUri, "seller_sig")
        coordinator.storeProfileFlow.value = profile.copy(
            logoUri = persistedLogo,
            stampUri = persistedStamp,
            sellerSignatureUri = persistedSig
        )
        coordinator.persistCurrentWorkspace()
    }
}

class MockCustomerRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : CustomerRepository {
    override val customers: StateFlow<List<Customer>> = coordinator.customersFlow.asStateFlow()

    override suspend fun upsertCustomer(customer: Customer) {
        coordinator.customersFlow.update { current ->
            val exists = current.any { it.id == customer.id }
            if (exists) {
                current.map { if (it.id == customer.id) customer else it }
            } else {
                listOf(customer) + current
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun deleteCustomer(customerId: String) {
        coordinator.customersFlow.update { current -> current.filterNot { it.id == customerId } }
        coordinator.persistCurrentWorkspace()
    }
}

class MockCatalogRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : CatalogRepository {
    override val items: StateFlow<List<CatalogItem>> = coordinator.catalogFlow.asStateFlow()

    override suspend fun upsertItem(item: CatalogItem) {
        coordinator.catalogFlow.update { current ->
            val exists = current.any { it.id == item.id }
            if (exists) {
                current.map { if (it.id == item.id) item else it }
            } else {
                listOf(item) + current
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun deleteItem(itemId: String) {
        coordinator.catalogFlow.update { current -> current.filterNot { it.id == itemId } }
        coordinator.persistCurrentWorkspace()
    }
}

class MockDocumentRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : DocumentRepository {
    override val documents: StateFlow<List<QuoteDocument>> = coordinator.documentsFlow.asStateFlow()

    private val _templates = MutableStateFlow(DocumentTemplatesCatalog.templates)
    override val templates: StateFlow<List<DocumentTemplate>> = _templates.asStateFlow()

    override suspend fun saveDocument(document: QuoteDocument) {
        coordinator.documentsFlow.update { current ->
            val exists = current.any { it.id == document.id }
            if (exists) {
                current.map { if (it.id == document.id) document else it }
            } else {
                listOf(document) + current
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun updateStatus(documentId: String, newStatus: DocumentStatus) {
        coordinator.documentsFlow.update { current ->
            current.map { doc ->
                if (doc.id == documentId) doc.copy(status = newStatus) else doc
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun convertProformaToInvoice(documentId: String) {
        coordinator.documentsFlow.update { current ->
            current.map { doc ->
                if (doc.id == documentId) {
                    val newNumber = doc.documentNumber.replace("QP-", "INV-")
                    doc.copy(
                        type = DocumentType.INVOICE,
                        status = DocumentStatus.CONVERTED,
                        documentNumber = newNumber
                    )
                } else {
                    doc
                }
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun updateSignature(
        documentId: String,
        strokes: List<SignatureStroke>,
        signerName: String,
        signedAtShamsi: String
    ) {
        coordinator.documentsFlow.update { current ->
            current.map { doc ->
                if (doc.id == documentId) {
                    doc.copy(
                        signatureStrokes = strokes,
                        signerName = signerName,
                        signedAtShamsi = signedAtShamsi
                    )
                } else {
                    doc
                }
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun updateTemplate(documentId: String, templateId: String) {
        coordinator.documentsFlow.update { current ->
            current.map { doc ->
                if (doc.id == documentId) doc.copy(templateId = templateId) else doc
            }
        }
        coordinator.persistCurrentWorkspace()
    }

    override suspend fun deleteDocument(documentId: String) {
        coordinator.documentsFlow.update { current -> current.filterNot { it.id == documentId } }
        coordinator.persistCurrentWorkspace()
    }

    override fun nextDocumentNumber(): String {
        val next = coordinator.sequenceCounter.getAndIncrement()
        coordinator.persistCurrentWorkspace()
        val year = ShamsiDateUtils.today().year
        return ShamsiDateUtils.toPersianDigits("QP-$year-$next")
    }
}

class MockSubscriptionRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : SubscriptionRepository {
    override val subscriptionState: StateFlow<SubscriptionState> = coordinator.subscriptionFlow.asStateFlow()

    override suspend fun consumeDailyQuotaIfApplicable(): Result<Unit> {
        coordinator.enforceSubscriptionExpiry()
        val current = coordinator.subscriptionFlow.value
        if (current.activePlan == SubscriptionPlan.FREE && current.finalizedTodayCount >= current.dailyFreeLimit) {
            return Result.failure(
                IllegalStateException("سهمیه نهایی‌سازی رایگان امروز (۱ سند) به پایان رسیده است. می‌توانید سند را به عنوان پیش‌نویس ذخیره کنید یا اشتراک خود را ارتقا دهید.")
            )
        }
        if (current.activePlan == SubscriptionPlan.FREE) {
            coordinator.subscriptionFlow.value = current.copy(finalizedTodayCount = current.finalizedTodayCount + 1)
            coordinator.persistCurrentWorkspace()
        }
        return Result.success(Unit)
    }

    override suspend fun switchPlanPreview(plan: SubscriptionPlan) {
        // اشتراک ماهانه و سالانه صرفاً پس از پرداخت آنلاین یا توسط پنل ادمین فعال می‌شوند.
        if (plan != SubscriptionPlan.FREE && coordinator.sessionFlow.value?.isAdmin != true) {
            return
        }
        val nowMillis = System.currentTimeMillis()
        val (expiry, startedAt, expiresAt) = when (plan) {
            SubscriptionPlan.FREE -> Triple("نامحدود (پلن پایه)", null, null)
            SubscriptionPlan.MONTHLY -> Triple(
                ShamsiDateUtils.addDaysFromToday(30).toNumericString(),
                nowMillis,
                nowMillis + WorkspaceCoordinator.PLAN_MONTHLY_MILLIS
            )
            SubscriptionPlan.YEARLY -> Triple(
                ShamsiDateUtils.addDaysFromToday(365).toNumericString(),
                nowMillis,
                nowMillis + WorkspaceCoordinator.PLAN_YEARLY_MILLIS
            )
        }
        coordinator.subscriptionFlow.update {
            it.copy(
                activePlan = plan,
                planExpiryShamsi = expiry,
                planStartedAtMillis = startedAt,
                planExpiresAtMillis = expiresAt,
                lastExpiredPlan = null
            )
        }
        coordinator.persistCurrentWorkspace()
    }
}

class MockAdminRepository(
    private val coordinator: WorkspaceCoordinator = WorkspaceCoordinator()
) : AdminRepository {
    override val accounts: StateFlow<List<AdminAccountSummary>> = coordinator.adminAccountsFlow.asStateFlow()

    override suspend fun refreshAccounts() {
        coordinator.refreshAdminAccountsFromCloud()
    }

    override suspend fun updateUserSubscription(targetUserId: String, plan: SubscriptionPlan): Result<Unit> =
        coordinator.adminUpdateUserPlan(targetUserId, plan)

    override suspend fun resetUserDailyQuota(targetUserId: String): Result<Unit> =
        coordinator.adminResetUserQuota(targetUserId)
}

class PendingPdfExportService : PdfExportService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun exportDocumentToPdf(document: QuoteDocument, store: StoreProfile): Result<String> {
        return Result.failure(UnsupportedOperationException("از دکمه خروجی PDF / چاپ در پیش‌نمایش سند استفاده کنید."))
    }
}

class PendingOnlineVerificationService : OnlineVerificationLinkService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun generateVerificationLink(documentId: String): Result<String> {
        return Result.failure(UnsupportedOperationException("برای اشتراک‌گذاری سریع فاکتور از دکمه QR کد و ارسال استفاده کنید."))
    }
}

class PendingPaymentGatewayService : PaymentGatewayService {
    override val isAvailableInCurrentVersion: Boolean = false
    override suspend fun initiatePlanCheckout(plan: SubscriptionPlan): Result<String> {
        return Result.failure(
            UnsupportedOperationException(
                "فعال‌سازی ${plan.titleFa} صرفاً پس از پرداخت آنلاین امکان‌پذیر است؛ درگاه پرداخت به‌زودی متصل می‌شود."
            )
        )
    }
}
